# Scaling the Read Path — Search & Availability

## Problem

During peak load (tatkal window), thousands of users simultaneously:
1. Search for stations (autocomplete)
2. Search for trains between stations
3. Check seat availability

All three currently hit PostgreSQL directly. Under tatkal load, read queries compete with write queries (bookings) on the same DB, degrading both.

---

## Architecture

```
Client → CDN → Search Service
                    │
                    ├── Elasticsearch (trains + stations)
                    │     - Autocomplete, fuzzy search, route queries
                    │     - Static data, updated via Debezium CDC
                    │
                    ├── Redis (availability counters)
                    │     - Leg-based confirmed counts
                    │     - Updated in real-time via Kafka events
                    │     - Cache-warm on first miss
                    │
                    └── PostgreSQL Read Replica (fallback)
                          - Segment-aware availability on cache miss
                          - Station order resolution
```

---

## Layer 1: Elasticsearch for Stations & Trains

### Stations Index

```json
PUT /stations
{
    "mappings": {
        "properties": {
            "id": { "type": "keyword" },
            "name": {
                "type": "text",
                "fields": {
                    "autocomplete": {
                        "type": "text",
                        "analyzer": "autocomplete_analyzer"
                    },
                    "keyword": { "type": "keyword" }
                }
            },
            "stationCode": {
                "type": "keyword",
                "fields": {
                    "autocomplete": {
                        "type": "text",
                        "analyzer": "autocomplete_analyzer"
                    }
                }
            }
        }
    },
    "settings": {
        "analysis": {
            "analyzer": {
                "autocomplete_analyzer": {
                    "type": "custom",
                    "tokenizer": "autocomplete_tokenizer",
                    "filter": ["lowercase"]
                }
            },
            "tokenizer": {
                "autocomplete_tokenizer": {
                    "type": "edge_ngram",
                    "min_gram": 1,
                    "max_gram": 20,
                    "token_chars": ["letter", "digit"]
                }
            }
        }
    }
}
```

**Query for `GET /stations?prefix=Jo`:**
```json
{
    "query": {
        "multi_match": {
            "query": "Jo",
            "fields": ["name.autocomplete", "stationCode.autocomplete"],
            "type": "best_fields"
        }
    }
}
```

### Trains Index

```json
PUT /trains
{
    "mappings": {
        "properties": {
            "id": { "type": "keyword" },
            "name": { "type": "text" },
            "trainNumberUp": { "type": "integer" },
            "trainNumberDown": { "type": "integer" },
            "effectiveFrom": { "type": "date" },
            "effectiveTo": { "type": "date" },
            "stations": {
                "type": "nested",
                "properties": {
                    "stationId": { "type": "keyword" },
                    "stationOrder": { "type": "integer" },
                    "runsMon": { "type": "boolean" },
                    "runsTue": { "type": "boolean" },
                    "runsWed": { "type": "boolean" },
                    "runsThu": { "type": "boolean" },
                    "runsFri": { "type": "boolean" },
                    "runsSat": { "type": "boolean" },
                    "runsSun": { "type": "boolean" }
                }
            }
        }
    }
}
```

**Query for `GET /trains?fromStationId=X&toStationId=Y&journeyDate=2026-06-12`:**
```json
{
    "query": {
        "bool": {
            "must": [
                {
                    "nested": {
                        "path": "stations",
                        "query": { "term": { "stations.stationId": "fromStationId" } },
                        "inner_hits": {}
                    }
                },
                {
                    "nested": {
                        "path": "stations",
                        "query": { "term": { "stations.stationId": "toStationId" } },
                        "inner_hits": {}
                    }
                }
            ],
            "filter": [
                { "bool": { "should": [
                    { "bool": { "must_not": { "exists": { "field": "effectiveFrom" } } } },
                    { "range": { "effectiveFrom": { "lte": "2026-06-12" } } }
                ]}},
                { "bool": { "should": [
                    { "bool": { "must_not": { "exists": { "field": "effectiveTo" } } } },
                    { "range": { "effectiveTo": { "gte": "2026-06-12" } } }
                ]}}
            ]
        }
    }
}
```

Post-filter in application: verify `fromStation.stationOrder < toStation.stationOrder` and check day-of-week from the nested station's running days.

### Data Sync: Debezium → Kafka → ES Sink

```
PostgreSQL (station, train, station_train tables)
    → Debezium CDC
    → Kafka topics (irctc.public.station, irctc.public.train, irctc.public.station_train)
    → Kafka Connect Elasticsearch Sink Connector
    → Elasticsearch indexes
```

Alternatively, since this data changes rarely (new train added, schedule updated):
- A startup job indexes all data on application boot
- A scheduled job re-indexes nightly
- No real-time sync needed (unlike availability)

### Docker Setup

```yaml
  elasticsearch:
    image: elasticsearch:8.13.0
    container_name: irctc-elasticsearch
    environment:
      - discovery.type=single-node
      - xpack.security.enabled=false
      - "ES_JAVA_OPTS=-Xms512m -Xmx512m"
    ports:
      - "9200:9200"
```

### Implementation Steps

1. Add ES to docker-compose
2. Create indexes with mappings on startup
3. Index all stations and trains (startup job)
4. Update `getAllStations` to query ES with DB fallback
5. Update `getTrainBetweenStations` to query ES with DB fallback
6. Add ES Java client dependency (`elasticsearch-java` or `elasticsearch-rest-high-level-client`)

---

## Layer 2: Availability Queries — Approach Comparison

### Approach A: Read Replica (Recommended)

Route availability queries to a PostgreSQL read replica instead of caching in Redis.

```
GET /availability → Read Replica (indexed query, 1-5ms)
```

**How it works:**
- Replica stays in sync via WAL streaming (replication lag <1ms same-AZ)
- Uses the same denormalized query with `boarding_station_order`/`arrival_station_order` indexes
- No additional code beyond routing reads to a different connection

**Pros:**
- Always accurate (no drift, no correction needed)
- Zero additional code/complexity
- No dedup problem (DB is source of truth)
- No cache warm events needed
- Standard PostgreSQL ops — well-understood failure modes

**Cons:**
- Slightly higher latency (1-5ms vs sub-ms Redis)
- Read replica can become bottleneck at extreme scale (100K+ queries/sec)
- Replication lag in rare cases (network partition)

### Approach B: Redis Leg Counters (Evaluated, Not Recommended for Our Scale)

Maintain per-leg confirmed/waitlisted counters in Redis, updated by Kafka consumer on booking/cancellation events.

```
GET /availability → Redis (sub-ms) → fallback to DB on cache miss
```

#### Core Concept: Leg-based Counters

A "leg" is one hop between consecutive stations. A train with 7 stations has 6 legs:
```
Leg 1: Station 1 → Station 2
Leg 2: Station 2 → Station 3
...
Leg 6: Station 6 → Station 7
```

A booking for segment 1→4 occupies legs 1, 2, 3. A booking for segment 4→7 occupies legs 4, 5, 6. They don't conflict — same seat can be used by both (segment sharing).

Availability for a requested segment = total seats minus the most occupied leg in that segment (the bottleneck leg):
```
Available for segment 3→6 = totalSeats - MAX(confirmed on leg 3, leg 4, leg 5)
```

#### Key Structure

```
Key:   leg:{trainId}:{journeyDate}:{coachType}:{legNumber}
Type:  Redis Hash
Fields: { "total": "18", "confirmed": "15", "waitlisted": "2" }
TTL:   (journeyDate - today + 1) days — auto-expires after journey
```

Example for Mandore Express AC1 on 2026-06-15:
```
leg:b2c3d4e5-...:2026-06-15:AC1:1 → { total: 18, confirmed: 18 }  (full for leg 1)
leg:b2c3d4e5-...:2026-06-15:AC1:2 → { total: 18, confirmed: 18 }  (full for leg 2)
leg:b2c3d4e5-...:2026-06-15:AC1:3 → { total: 18, confirmed: 15 }  (3 available for leg 3)
leg:b2c3d4e5-...:2026-06-15:AC1:4 → { total: 18, confirmed: 10 }  (8 available for leg 4)
leg:b2c3d4e5-...:2026-06-15:AC1:5 → { total: 18, confirmed: 5 }
leg:b2c3d4e5-...:2026-06-15:AC1:6 → { total: 18, confirmed: 5 }
```

Query: "availability for segment 3→6?"
```
MAX(confirmed on legs 3, 4, 5) = MAX(15, 10, 5) = 15
Available = 18 - 15 = 3
```

#### How Counters are Updated

**On BOOKING_CONFIRMED event (from Kafka consumer):**
```java
// Booking for segment fromOrder=1, toOrder=4, confirmedCount=2
for (int leg = 1; leg < 4; leg++) {
    HINCRBY leg:{trainId}:{date}:{coachType}:{leg} "confirmed" 2
}
```

**On BOOKING_CANCELLED event:**
```java
// Cancellation for segment fromOrder=1, toOrder=4, cancelledCount=1
for (int leg = 1; leg < 4; leg++) {
    HINCRBY leg:{trainId}:{date}:{coachType}:{leg} "confirmed" -1
}
```

**Why HINCRBY works:** Redis is single-threaded. Concurrent increments from multiple consumers are serialized at the Redis level — no race conditions on the counter itself.

#### Cache Warm: Solving the Cold Cache Problem

The cache is empty until the first booking event for a train/date/coach flows through Kafka. But users query availability before any bookings are made for that day.

**Flow:**
```
1. User requests availability
2. Redis cache miss (no leg keys exist for this train/date/coach)
3. Fall back to DB query → return result to user immediately
4. Emit CACHE_WARM event to Kafka (via outbox table)
5. Consumer picks up event
6. Consumer queries DB for current state:
     SELECT leg, status, COUNT(*) FROM (
         SELECT generate_series(boarding_station_order, arrival_station_order - 1) AS leg, bd.status
         FROM booking_detail bd JOIN booking b ...
         WHERE status IN ('CONFIRMED', 'WAITLIST')
     ) GROUP BY leg, status
7. HSET absolute values into Redis (not HINCRBY — idempotent)
8. SET dedup flag: "warmed:{trainId}:{date}:{coachType}" NX EX 86400
9. Next request → cache hit
```

**Dedup flag:** Ensures only one warm runs per train/date/coach per day. Multiple CACHE_WARM events (from concurrent cache misses) are idempotent — second one sees the flag and skips.

**HSET vs HINCRBY for warming:** Warm uses HSET (absolute) because it's loading historical state. After warming, Kafka events use HINCRBY (incremental) to keep the cache updated in real-time.

#### The Dedup Problem (Critical Flaw)

The Kafka consumer does:
1. Read event
2. HINCRBY in Redis
3. Commit Kafka offset

If the consumer crashes between step 2 and step 3:
- On restart, it reprocesses the event (offset not committed)
- HINCRBY runs again → counter double-counted

**Attempted solutions:**

**A. Dedup key before increment:**
```java
SET processed:{eventId} NX EX 86400 → if null, skip
HINCRBY ...
```
Problem: crash between SET and HINCRBY → dedup key exists but counter never incremented (under-count).

**B. Dedup key after increment:**
```java
HINCRBY ...
SET processed:{eventId} EX 86400
```
Problem: crash between HINCRBY and SET → no dedup key → reprocesses → double-count.

**C. Lua script (atomic dedup + increment):**
```lua
if redis.call('EXISTS', dedup_key) == 1 then return 0 end
redis.call('SET', dedup_key, '1', 'EX', 86400)
redis.call('HINCRBY', leg_key, field, count)
return 1
```
Problem: a booking spans multiple legs (e.g., 6 legs). Can't atomically increment 6 different keys in one Lua script (different hash slots in Redis Cluster).

**D. Periodic correction job:**
Accept occasional double-counts. Run a job every 5 minutes that HSET absolute values from DB, correcting any drift.

This is the approach we implemented — but it means:
- Counter is eventually consistent (up to 5 min drift)
- Correction job adds DB load (queries booking_detail for active trains)
- Correction job needs ShedLock (only one pod runs it)
- More moving parts to monitor and fail

#### Why a Flat Counter Doesn't Work

A simpler approach — one counter per train/date/coach — was considered first:
```
availability:{trainId}:{date}:{coachType} → { total: 18, booked: 15 }
```

**This breaks with segment sharing:**
```
18 seats booked for segment 1→4
0 seats booked for segment 4→7

Flat counter says: booked = 18, available = 0
But for segment 4→7: actually 18 available!
```

The leg-based approach solves this but at the cost of 6 keys per coach type instead of 1.

#### Scale Numbers

```
3000 trains × 4 coach types × 6 legs × 60 days = 4.3 million Redis keys
Each key ~100 bytes (hash with 2-3 fields)
Total memory: ~430 MB
```

Manageable for a single Redis instance. But add the dedup keys (one per event, 86400s TTL), warm flags, and operational overhead — it's a significant Redis deployment to maintain.

#### Pros

- Sub-millisecond reads (no DB involvement on cache hit)
- No load on any database for availability queries
- Horizontally scalable (Redis Cluster for more memory/throughput)
- Real-time updates via Kafka (counter reflects booking within seconds)

#### Cons

- High complexity: leg counters + cache warm + dedup + correction job + monitoring
- Drift: HINCRBY can double-count on consumer crash/restart (eventual consistency)
- Dedup problem has no clean atomic solution across multiple legs
- Needs periodic correction job (adds DB load, ShedLock, monitoring)
- Cache miss on first query per train/date/coach (cold start latency)
- More failure modes: Redis down (full fallback), stale counters, warm race conditions
- ~500 lines of infrastructure code (AvailabilityCacheService, consumer updates, warm handler)
- Operationally: must monitor counter drift, correction job health, Redis memory

#### When This Approach Makes Sense

- >100K availability queries/sec (read replica cannot handle the throughput)
- Sub-millisecond latency is a hard requirement (real-time ticker display)
- Multiple regions need local availability reads (Redis can replicate globally)
- Read replicas are saturated and adding more is not cost-effective

### Decision: Approach A (Read Replica)

| Criteria | Read Replica | Redis Counters |
|----------|-------------|----------------|
| Accuracy | Always correct | Eventually correct (needs correction) |
| Latency | 1-5ms | <1ms |
| Complexity | Minimal (connection routing) | High (cache warm, dedup, correction) |
| Failure modes | Replica lag, failover | Redis down, double-count, stale data |
| Code changes | One config change | ~500 lines of cache infrastructure |
| Ops overhead | Standard PG replication | Monitor drift, correction jobs |
| When to reconsider | >100K availability queries/sec | — |

**For our throughput, the 1-5ms vs sub-ms difference is not worth the complexity.** The read replica approach gives us accuracy guarantees with zero additional code.

**Redis remains valuable for:**
- Seat locks (per-seat SET NX during hold) ✓
- Waiting room (ZSET for tatkal queue) ✓
- Rate limiting (INCR per second) ✓

**Not for:**
- Availability counters (read replica handles this)

---

## Layer 3: CDN Caching

### What to Cache at CDN Level

| Endpoint | CDN TTL | Why |
|----------|---------|-----|
| `GET /stations?prefix=` | 1 hour | Stations change rarely |
| `GET /trains?from=&to=&date=` | 5 minutes | Same route/date gives same trains for everyone |
| `GET /availability` | No CDN | Real-time, user-specific segment |

### CDN Headers

```
GET /stations → Cache-Control: public, max-age=3600
GET /trains → Cache-Control: public, max-age=300
GET /availability → Cache-Control: no-store
```

---

## Fallback Strategy

Every layer has a fallback to ensure availability even if a component fails:

```
Elasticsearch down → fall back to PostgreSQL for station/train search
Redis down → fall back to PostgreSQL for availability
PostgreSQL primary down → read replica handles all reads
```

### Circuit Breaker Pattern

```java
// Pseudocode
try {
    result = elasticsearch.search(query);
} catch (ElasticsearchException | TimeoutException e) {
    circuitBreaker.recordFailure();
    result = postgres.search(query);  // fallback
}
```

After N consecutive failures, circuit opens → all requests go directly to DB fallback for a cooldown period → then half-open (try ES again).

---

## Summary: Read Path by API

| API | Primary | Fallback | Cache TTL |
|-----|---------|----------|-----------|
| `GET /stations?prefix=` | Elasticsearch | PostgreSQL | CDN: 1hr |
| `GET /trains?from=&to=&date=` | Elasticsearch | PostgreSQL | CDN: 5min |
| `GET /availability` | Redis leg counters | PostgreSQL (read replica) | None |

---

## Layer 4: PostgreSQL Read Replicas

### Why

During tatkal, the primary DB handles write-heavy operations (bookings, seat holds, cancellations). Read queries (availability fallback, station orders, user bookings) should not compete with writes on the same instance.

### Architecture

```
Application
    ├── Writes (booking, cancel, seat_hold) → Primary DB
    └── Reads (availability fallback, station orders, user queries) → Read Replica(s)
```

### Setup (AWS RDS Example)

```
Primary:   irctc-db-primary.xxx.rds.amazonaws.com:5432
Replica 1: irctc-db-replica-1.xxx.rds.amazonaws.com:5432
Replica 2: irctc-db-replica-2.xxx.rds.amazonaws.com:5432
```

Replicas stay in sync via WAL streaming (replication lag typically <1ms same-AZ).

### Application-Level Routing

Two connection pools:

```java
public final class DataSourceUtil {

    private static final HikariDataSource PRIMARY;    // for writes
    private static final HikariDataSource REPLICA;    // for reads

    static {
        HikariConfig primaryConfig = new HikariConfig();
        primaryConfig.setJdbcUrl("jdbc:postgresql://primary-host:5432/irctc");
        primaryConfig.setMaximumPoolSize(20);
        PRIMARY = new HikariDataSource(primaryConfig);

        HikariConfig replicaConfig = new HikariConfig();
        replicaConfig.setJdbcUrl("jdbc:postgresql://replica-host:5432/irctc");
        replicaConfig.setReadOnly(true);
        replicaConfig.setMaximumPoolSize(30);
        REPLICA = new HikariDataSource(replicaConfig);
    }

    public static Connection getWriteConnection() throws SQLException {
        return PRIMARY.getConnection();
    }

    public static Connection getReadConnection() throws SQLException {
        return REPLICA.getConnection();
    }
}
```

### Query Routing

| Operation | Connection | Why |
|-----------|-----------|-----|
| `insertBookingSql` | Write (Primary) | Modifies data |
| `insertSeatHoldSql` | Write (Primary) | Modifies data |
| `cancelBooking` | Write (Primary) | Modifies data |
| `selectAvailableSeats` | Write (Primary) | Needs latest state for correctness |
| `getTrainAvailability` (DB fallback) | Read (Replica) | Display only, slight staleness OK |
| `getAllStations` (DB fallback) | Read (Replica) | Static data |
| `getTrainBetweenStations` (DB fallback) | Read (Replica) | Static data |
| `getUserBookings` | Read (Replica) | Display only |
| Station order resolution | Read (Replica) | Static data |

### Replication Lag Consideration

- Display queries (availability, my bookings): <1ms lag acceptable
- Seat selection during booking: must use primary (needs latest cancellations/holds)
- Waitlist promotion queries: use primary (needs accurate count for correctness)

### Multiple Replicas with Load Balancing

PostgreSQL JDBC driver supports comma-separated hosts:

```
jdbc:postgresql://replica-1:5432,replica-2:5432/irctc?loadBalanceHosts=true
```

Distributes connections across replicas automatically.

---

## Layer 5: Table Partitioning (Future)

### Why

As bookings accumulate (billions of rows over years), table scans and index maintenance become expensive. Partitioning keeps each partition small and scannable.

### Partition Strategy

| Table | Partition Key | Scheme | Why |
|-------|--------------|--------|-----|
| `booking` | `journey_date` | Monthly range | All queries filter by journey_date; old months archivable |
| `booking_detail` | `journey_date` | Monthly range (co-located with booking) | Joined with booking on same date |
| `seat_hold` | `journey_date` | Monthly range | Short-lived rows, entire past partitions can be dropped |
| `booking_payment` | None (keep flat) | — | Queried by booking_id, not date-scoped |

### Schema Change

```sql
CREATE TABLE booking (
    booking_id UUID NOT NULL,
    journey_date DATE NOT NULL,
    ...
    PRIMARY KEY (booking_id, journey_date)
) PARTITION BY RANGE (journey_date);

CREATE TABLE booking_2026_06 PARTITION OF booking
    FOR VALUES FROM ('2026-06-01') TO ('2026-07-01');
CREATE TABLE booking_2026_07 PARTITION OF booking
    FOR VALUES FROM ('2026-07-01') TO ('2026-08-01');
CREATE TABLE booking_default PARTITION OF booking DEFAULT;
```

Note: Primary key must include the partition key (`journey_date`). Foreign keys referencing partitioned tables are not supported — use application-level integrity or triggers.

### Partition Management

**Recommended: `pg_partman` extension**

```sql
-- Install and configure
CREATE EXTENSION pg_partman;
SELECT partman.create_parent(
    p_parent_table := 'public.booking',
    p_control := 'journey_date',
    p_type := 'range',
    p_interval := 'monthly',
    p_premake := 3              -- create 3 months ahead
);
```

`pg_partman` automatically:
- Creates future partitions (3 months ahead)
- Can drop/detach old partitions (configurable retention)
- Catches up if a run is missed

**Alternative options:**

| Option | Pros | Cons |
|--------|------|------|
| `pg_partman` | Purpose-built, handles edge cases, no app code | Requires extension install |
| `pg_cron` | Native to PG, simple DDL execution | Manual retention logic, no catch-up |
| Application ShedLock job | Full control, familiar pattern | App must be running, another ShedLock entry |

**Safety net:** The `DEFAULT` partition catches rows when no matching partition exists. Monitor rows in default — if any appear, partition creation is behind schedule.

### Archival Strategy

```sql
-- After journey date passes, detach and archive
ALTER TABLE booking DETACH PARTITION booking_2026_01;
-- Move to cold storage or drop
DROP TABLE booking_2026_01;  -- or pg_dump first
```

Old seat_hold partitions can be dropped aggressively — holds expire in 5 minutes, past-date partitions are guaranteed empty.

### Application Code Impact

**None** — PostgreSQL routes queries to the correct partition transparently. All existing queries with `WHERE journey_date = ?` automatically scan only the relevant partition. No code changes needed.

### When to Implement

- When `booking` table exceeds ~100M rows
- When index maintenance (VACUUM, REINDEX) starts taking too long
- When query performance degrades despite proper indexing

---

## Implementation Priority

1. ✅ Redis availability cache (done)
2. ✅ Cache warm via Kafka (done)
3. ✅ Add Elasticsearch to docker-compose (done)
4. ✅ Create station index + autocomplete (done)
5. ✅ Create train index with nested stations (done)
6. ✅ Index data on startup (done)
7. ✅ Update search APIs with ES queries + fallback (done)
8. ⬜ Add CDN headers to responses
9. ⬜ Circuit breaker for ES/Redis failures
10. ⬜ PostgreSQL read replica setup + DataSourceUtil split
11. ⬜ Table partitioning with pg_partman
