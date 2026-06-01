# IRCTC Train Booking System

A train booking system modeled after IRCTC, built to explore system design challenges at scale: concurrent seat allocation, segment-based availability, waitlists, payment flows, and high-throughput tatkal booking.

## Quick Start

```bash
# Start infrastructure (Postgres, Redis, Kafka, Debezium, Elasticsearch)
docker-compose up -d

# Wait ~30s for services to initialize, then register Debezium connector
./debezium/register-connector.sh

# Run the application
mvn spring-boot:run

# Open the UI
http://localhost:8080
```

## Architecture

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                              Client (Browser)                                 │
├─────────────────────────────────────────────────────────────────────────────┤
│                          Spring Boot Application                             │
│                                                                              │
│  Controllers: Search | Booking | Payment | User                             │
│  Services:    SearchService | BookingService | PaymentService | UserService  │
├─────────────────────────────────────────────────────────────────────────────┤
│                           Infrastructure                                     │
│                                                                              │
│  PostgreSQL ──── Primary (writes) + Read Replica (reads)                    │
│  Redis ───────── Seat locks (SET NX) + Waiting room (ZSET)                  │
│  Kafka ──────── Event streaming (outbox → Debezium → consumers)             │
│  Elasticsearch ─ Station/train search (autocomplete, route queries)          │
└─────────────────────────────────────────────────────────────────────────────┘
```

## API Endpoints

### Search
| Method | Endpoint | Description |
|--------|----------|-------------|
| GET | `/api/search/stations?prefix=` | Station autocomplete |
| GET | `/api/search/trains?fromStationId=&toStationId=&journeyDate=&bookingCategory=` | Find trains on route |
| GET | `/api/search/availability?trainId=&fromStationId=&toStationId=&journeyDate=` | Seat availability per coach |

### Booking
| Method | Endpoint | Description |
|--------|----------|-------------|
| POST | `/api/booking/hold` | Hold seats (or queue in tatkal waiting room) |
| GET | `/api/booking/hold/status?waitroomId=` | Poll waiting room position |
| POST | `/api/booking/hold/confirm` | Confirm hold after waiting room release |
| POST | `/api/booking` | Create booking (after payment) |
| POST | `/api/booking/cancel` | Cancel booking (with refund) |
| GET | `/api/booking/my-bookings?userId=` | User's booking history |

### Payment
| Method | Endpoint | Description |
|--------|----------|-------------|
| POST | `/api/payment/initiate` | Start payment |
| GET | `/api/payment/status?transactionId=` | Poll payment status |
| POST | `/api/payment/refund?transactionId=&amount=` | Initiate refund |

### User
| Method | Endpoint | Description |
|--------|----------|-------------|
| POST | `/api/user/register` | Register new user |
| POST | `/api/user/validate` | Login |
| GET | `/api/user?userId=` | Get user profile |

## Booking Flow

```
1. Search trains between stations
2. Check availability (segment-aware, per coach type)
3. Hold seats
   ├── Non-tatkal: direct hold via Redis seat locks → DB seat_hold
   └── Tatkal (10:00 AM window): waiting room (ZSET) → poll → confirm
4. Payment (mock gateway)
5. Create booking
   ├── Confirmed passengers → seat assigned
   └── Waitlisted passengers → no seat, waitlist number assigned
6. Outbox event → Debezium → Kafka → consumers (waitlist promotion, notifications)
```

## Key Design Decisions

### Segment-based Seat Sharing
A seat booked Delhi→Agra (stations 1-4) is available for Agra→Jaipur (stations 4-7). Availability is computed using `boarding_station_order` / `arrival_station_order` denormalized on booking rows.

### Per-seat Redis Locks (No DB FOR UPDATE)
Instead of locking coach rows in PostgreSQL, individual seats are locked in Redis (`SET NX EX 60`). This eliminates DB-level contention during concurrent bookings. The DB `NOT EXISTS` guard acts as a safety net.

### Tatkal Virtual Waiting Room
During tatkal window (configurable), the `/hold` endpoint queues users in a Redis ZSET. Time-based release at 100 users/sec provides FIFO fairness. Users poll `/hold/status` until READY, then call `/hold/confirm`.

### Waitlist with 10% Buffer
When seats are exhausted, up to 10% additional bookings are accepted as WAITLIST. On cancellation, the next waitlisted passenger (by waitlist_number) is promoted via Kafka consumer.

### Transactional Outbox + Debezium
All state changes (booking confirmed, cancelled) write an event to `booking_event_outbox` in the same transaction. Debezium tails the PostgreSQL WAL and streams events to Kafka — no dual-write inconsistency.

### Read/Write Separation
- Writes (booking, cancellation, seat holds) → PostgreSQL primary
- Reads (availability, search, my bookings) → PostgreSQL read replica
- Search (stations, trains) → Elasticsearch with DB fallback

## Database Schema

```
station ─────┐
platform ────┤
train ───────┼── station_train (route + schedule)
coach ───────┤
seat ────────┘

user ────── passenger

booking ──── booking_detail (CONFIRMED / WAITLIST / CANCELLED)
         ├── booking_payment (SUCCESS / REFUND_INITIATED / REFUNDED)
         └── seat_hold (HELD / WAITLIST, with expiry)

booking_event_outbox (transactional outbox for CDC)
shedlock (distributed lock for scheduled jobs)
```

## Infrastructure Services

| Service | Port | Purpose |
|---------|------|---------|
| PostgreSQL | 5432 | Primary database (wal_level=logical) |
| Redis | 6379 | Seat locks + waiting room |
| Kafka | 9092 | Event streaming |
| Zookeeper | 2181 | Kafka coordination |
| Kafka Connect | 8083 | Debezium CDC connector |
| Kafka UI | 8085 | Topic/message browser |
| Elasticsearch | 9200 | Station/train search |

## Project Structure

```
src/main/java/org/learning/
├── config/              ShedLock configuration
├── consumer/            Kafka event consumer (waitlist promotion, cache updates)
├── controller/          REST API controllers
├── dbEntity/            Database entity POJOs
├── model/               Request/response DTOs
├── scheduler/           Scheduled jobs (waitlist promotion fallback)
├── service/             Business logic
│   ├── IrctcBookingServiceImpl    Booking + cancellation + seat hold
│   ├── SearchServiceImpl          Availability + train/station search
│   ├── WaitingRoomService         Tatkal queue management
│   ├── SeatLockService            Redis per-seat locking
│   ├── ElasticsearchSearchService ES queries
│   ├── MockPaymentService         Payment gateway mock
│   └── UserServiceImpl            User registration + auth
└── util/                DataSourceUtil, RedisUtil, ElasticsearchUtil

src/main/resources/
├── static/              Frontend (HTML + vanilla JS)
├── docs/                Design documents
│   ├── scaling-write-path.md    Tatkal scaling approaches (3 evaluated)
│   └── scaling-read-path.md    Read path: ES, Redis cache, read replicas
└── application.properties

init-db/                 SQL schema + seed data
debezium/                Connector registration script
```

## Design Documents

Detailed analysis of scaling approaches with trade-offs:

- **[Scaling Write Path](src/main/resources/docs/scaling-write-path.md)** — Approach 1 (Redis Streams queue), Approach 2 (per-seat locks + waiting room), Approach 3 (pre-materialized seats, rejected). Includes critical review of each.
- **[Scaling Read Path](src/main/resources/docs/scaling-read-path.md)** — Elasticsearch for search, Redis leg counters vs read replicas for availability, CDN caching, table partitioning.

## Tech Stack

- Java 17 + Spring Boot 3.2
- PostgreSQL 16 (wal_level=logical for CDC)
- Redis 7 (Lettuce client)
- Apache Kafka (Confluent 7.6)
- Debezium 2.6 (PostgreSQL CDC connector)
- Elasticsearch 8.13
- HikariCP (connection pooling)
- ShedLock (distributed scheduling)
- BCrypt (password hashing)
