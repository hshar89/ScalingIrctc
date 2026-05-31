# Scaling the Write Path — Tatkal Booking

## Problem

During tatkal window (10:00 AM), thousands of users simultaneously attempt to book seats on the same train. The current approach:
1. `FOR UPDATE OF c` locks coach rows — serializes all bookings for the same coach type
2. One slow transaction blocks all others
3. DB becomes the bottleneck under concurrent load

---

## Approach 1: Redis Streams + Async Poll-based Seat Allocation

### Overview

Replace synchronous seat hold with an async queue-based model. Clients submit hold requests to a Redis stream, a worker processes them sequentially, and clients poll for results.

### Client Flow

```
POST /api/booking/hold → 202 { requestId: "abc" }
GET /api/booking/hold/status?requestId=abc → { status: "PENDING" }
GET /api/booking/hold/status?requestId=abc → { status: "SUCCESS", holdGroupId: "xyz" }
```

### Architecture

```
Client → API Server → Redis Stream (XADD) → Worker (XREADGROUP) → PostgreSQL
                ↑                                      │
                └──── Redis (GET result:{requestId}) ◀─┘ (SET result:{requestId})
```

### Stream Key Design

One stream per train + journey date (not per coach type):
- Key: `hold_stream:{trainId}:{dateOfJourney}`
- Example: `hold_stream:12461:2026-06-12`
- Estimated peak: ~21,000 streams (3000 trains × 7 days lookahead)
- Coach type serialization within the same stream is acceptable since hold processing is fast (<50ms)

### Active Stream Discovery

- `active_streams` — Redis SET tracking which streams currently have pending work
- On XADD: `SADD active_streams {streamKey}`
- Pods poll `active_streams` to discover work

### Pod Assignment (Consistent Hashing)

- Each pod knows total pod count + its own index
- `hash(streamKey) % podCount` → determines which pod owns which stream
- Pod only calls `XREADGROUP` on streams assigned to it
- On scale-up/down: streams reassign, unacked messages claimed via `XCLAIM`

### Worker Design

- One worker thread per assigned stream
- Uses `XREADGROUP GROUP workers consumer-{podId} COUNT 1 BLOCK 5000`
- Processes one hold request at a time per stream → natural serialization, no DB locks
- Writes result to Redis: `SET hold_result:{requestId} {json} EX 300`
- Acknowledges message: `XACK`

### Stream Lifecycle

- Created implicitly on first `XADD`
- Set `EXPIRE` on stream key = journey date + 1 day
- Nightly cleanup job: `DEL` streams for past journey dates, `SREM active_streams`

### Failure Handling

- Worker dies → unacked messages stay in pending list
- Another pod detects pending messages older than threshold (e.g., 30s)
- Claims them via `XCLAIM` and reprocesses
- Client polling has max retries (10 attempts × 2s = 20s), shows "Try again" on timeout

### What Changes

| Component | Change |
|-----------|--------|
| `POST /api/booking/hold` | Generate requestId, XADD to stream, return 202 |
| `GET /api/booking/hold/status` | New endpoint — read result from Redis |
| `SeatHoldWorker` | New class — XREADGROUP, process holds, write results |
| `IrctcBookingServiceImpl.initiateSeatHold` | Called by worker, removes `FOR UPDATE` |
| Redis | New dependency — streams + result store |
| UI | Poll `/hold/status` every 2s after submitting |

### What Doesn't Change

- `bookSeats` (after hold + payment) stays synchronous — fast since hold guarantees seats
- Payment flow stays synchronous
- DB schema stays the same

### Tradeoffs

| Pro | Con |
|-----|-----|
| Eliminates DB lock contention | Adds Redis as infrastructure dependency |
| FIFO fairness guaranteed | Additional latency (poll interval) |
| Scales horizontally (more pods = more throughput) | Complexity: stream discovery, pod assignment, failover |
| DB writes are predictable and sequential | Eventual consistency on availability display |
| No thundering herd on DB | Need monitoring for queue depth + processing lag |

### Critical Review

#### Strengths
- Clean separation of contention from compute — serializing via queue means PostgreSQL never sees concurrent `FOR UPDATE`
- Stream-per-train-per-date is the right granularity — per-coach-type would add coordination complexity for negligible benefit at <50ms processing time
- `XCLAIM` for failure recovery leverages Redis Streams' pending entry list (PEL) — purpose-built for this
- `active_streams` SET for discovery avoids scanning 21,000+ possible stream keys

#### Flaws

**1. Throughput ceiling (critical):** One worker per stream at ~50ms/hold = 20 holds/second. For a tatkal train with 578 seats and 10,000+ requests in 30 seconds, queue depth hits ~9,500. Draining takes ~8 minutes. Users at the back wait minutes for a guaranteed failure (seats exhausted in first ~30 seconds of processing).

**2. No backpressure on XADD:** API server enqueues and returns 202 regardless of queue depth. No `MAXLEN` on the stream, no rejection when seats are already exhausted. Users pile into a queue with zero chance of success.

**3. Consistent hashing breaks during rolling deploys:** Pods must agree on total count and position. During deployment, cluster membership is inconsistent — streams can be double-owned (breaks serialization guarantee) or unowned (messages pile up).

**4. 2-second poll interval is hostile for tatkal:** Users wait 2-6 seconds minimum. In a race where every second matters, this UX is unacceptable compared to synchronous alternatives.

**5. No idempotency:** If client's network drops after 202 but before receiving it, re-submission creates a duplicate hold request. No dedup key in the stream payload.

#### Missing Pieces

- **Redis failure mode:** In-flight requests already 202'd are lost if Redis dies. No mention of persistence mode, Sentinel, or Cluster HA.
- **Worker failure handling:** What happens when `initiateSeatHold` fails inside the worker (DB down, constraint violation)? No retry/NACK/dead-letter semantics specified.
- **Clock skew for XCLAIM:** If pods use wall clock to determine "older than 30s," clock skew causes premature claiming of messages still being processed by a slow-but-alive worker.
- **Observability:** No concrete metrics defined — need alerting on stream depth exceeding seat count, worker latency > 50ms, consumer lag, XCLAIM rates.
- **Client recovery:** If worker writes seat_hold to DB but crashes before `SET hold_result:{requestId}`, client polls forever. Need a reconciliation endpoint querying PostgreSQL by userId.

---

## Approach 2: Redis Distributed Lock per Seat (No DB Lock, Synchronous)

### Overview

Keep `initiateSeatHold` synchronous but replace the DB `FOR UPDATE` lock with per-seat Redis locks. Query available seats, lock them individually in Redis, then write seat_hold rows to the DB. No queue, no polling — client gets an immediate response.

### Client Flow (unchanged)

```
POST /api/booking/hold → 200 { holdGroupId: "xyz" }  (or 409 on failure)
```

### Architecture

```
Client → API Server → Redis (SET NX per seat) → PostgreSQL (INSERT seat_hold)
```

### Redis Lock Key Design

```
Key:   seat_lock:{seatId}:{trainId}:{journeyDate}
Value: {userId}:{holdGroupId}
TTL:   300 seconds (matches seat_hold expiry)
```

### Detailed Flow

1. Query available seat IDs from DB (no lock, read-only) — fetch more than needed (e.g., need 5, fetch 10)
2. Iterate through candidate seats, attempt `SET seat_lock:{seatId}:{trainId}:{date} NX EX 300` on each
3. Skip any that are already locked, continue until enough are acquired
4. If enough seats locked → INSERT `seat_hold` rows in DB → return success
5. If not enough seats available even after trying all candidates → release acquired locks → return failure

### Atomicity: Handling Partial Lock Failures

Need 5 seats, fetched 10 candidates:

```
Seat 1:  SET NX → OK ✓ (1 of 5)
Seat 2:  SET NX → OK ✓ (2 of 5)
Seat 3:  SET NX → FAIL (skip, already locked by another user)
Seat 4:  SET NX → OK ✓ (3 of 5)
Seat 5:  SET NX → FAIL (skip)
Seat 6:  SET NX → OK ✓ (4 of 5)
Seat 7:  SET NX → OK ✓ (5 of 5) → DONE
```

If all 10 candidates are locked and you only got 3 → release those 3, return FAILED.

### DB Insert with Safety Check (Belt and Suspenders)

After acquiring Redis locks, INSERT with a NOT EXISTS guard:

```sql
INSERT INTO seat_hold (id, hold_group_id, seat_id, user_id, train_id, journey_date, held_at, expires_at)
SELECT ?, ?, ?, ?, ?, ?, NOW(), NOW() + INTERVAL '5 minutes'
WHERE NOT EXISTS (
    SELECT 1 FROM seat_hold
    WHERE seat_id = ? AND train_id = ? AND journey_date = ? AND expires_at > NOW()
)
```

If Redis lock was stale or a race occurred, the DB rejects the duplicate. If the INSERT returns 0 rows affected, release the Redis lock for that seat and try the next candidate.

### What's Removed

- `FOR UPDATE OF c` — gone entirely
- `lockCoachesSql` — not needed
- Coach-level serialization — different users booking different seats in the same coach proceed in parallel

### What's Kept

- `selectAvailableSeats` query — still used but fetches more candidates than needed
- `bookedCountSql` — used for fast availability check before attempting locks
- `seat_hold` table — remains the source of truth
- Expiry logic — Redis TTL mirrors `seat_hold.expires_at`

### Cleanup

- Redis locks expire naturally via TTL (same 5 min as seat_hold)
- On successful booking (`bookSeats`) → explicitly `DEL` the locks
- On payment failure / hold expiry → locks expire automatically, seats become available

### Changes Needed

| Component | Change |
|-----------|--------|
| `IrctcBookingServiceImpl.initiateSeatHold` | Remove `FOR UPDATE`, add Redis lock acquisition loop |
| `selectAvailableSeats` | Fetch 2x candidates (e.g., need 5, fetch 10) |
| Redis | New dependency — lock store |
| `IrctcBookingServiceImpl.bookSeats` | After booking confirmed, DEL Redis locks |
| No new endpoints | Flow stays synchronous |

### Tradeoffs

| Pro | Con |
|-----|-----|
| Synchronous — no polling, immediate response | Not strictly FIFO fair (whoever locks first wins) |
| Simple — no queues, workers, or stream management | Under extreme contention, users may collide and retry |
| Per-seat granularity — maximum parallelism | Need to handle partial lock cleanup on failure |
| DB write contention eliminated | Redis becomes critical path (if Redis down, holds fail) |
| Easy to reason about — same code flow, just faster locks | Slightly more seats fetched per query (fetch 2x) |

### Comparison with Approach 1

| Criteria | Approach 1 (Queue) | Approach 2 (Per-seat Lock) |
|----------|-------------------|---------------------------|
| Client experience | Async polling (2s+ delay) | Synchronous (immediate) |
| Complexity | High (workers, streams, discovery) | Low (Redis SET NX) |
| Fairness | Strict FIFO | Best-effort (first to lock wins) |
| Contention handling | Zero (serialized by queue) | Collisions possible, handled by skip+retry |
| DB load | Sequential writes (one at a time) | Concurrent writes (but no row locks) |
| Latency | Higher (poll interval) | Lower (sub-second) |
| Best for | Extreme contention (one train, all India wants it) | High concurrency with some seat diversity |

### Throttling Layer: Rate Limiting + Virtual Waiting Room

Per-seat locks work well under moderate concurrency, but during tatkal on popular trains (e.g., Rajdhani Delhi-Mumbai), 10,000+ users hit simultaneously. This causes excessive lock collisions and retry storms. The solution is to throttle upstream so per-seat locks only see manageable load.

#### Layered Architecture

```
10,000 users → Virtual Waiting Room → Rate Limiter (100/sec) → Per-seat Redis Lock → DB
                    (Redis ZSET)          (Token Bucket)
```

#### Virtual Waiting Room

- **When:** Tatkal bookings between 9:59 AM IST and 11:00 AM IST (1 minute before tatkal opens to allow queue buildup)
- **How:** User joins a Redis sorted set: `ZADD waitroom:{trainId}:{date} {timestamp} {userId}`
- **Position:** `ZRANK waitroom:{trainId}:{date} {userId}` → "You are #342 in queue"
- **Release:** A scheduler pops users from the sorted set at a fixed rate (e.g., 100/sec)
- **Token:** Released user gets a short-lived token (`SET booking_token:{userId}:{trainId} NX EX 60`) that the `/hold` endpoint validates before proceeding

#### Rate Limiter

- Token bucket per `trainId:date` — allows N requests/second through to the hold logic
- Implemented via Redis: `INCR rate:{trainId}:{date}:{second}` with TTL of 2s
- If count exceeds threshold → reject with 429 Too Many Requests
- Acts as a safety net even if waiting room is bypassed

#### Flow with Waiting Room

```
Client                    API Server               Redis                    Hold Logic
  │                          │                       │                         │
  │── POST /waitroom/join ──▶│                       │                         │
  │                          │── ZADD waitroom ─────▶│                         │
  │◀── { position: 342 } ───│                       │                         │
  │                          │                       │                         │
  │── GET /waitroom/status ─▶│                       │                         │
  │◀── { position: 42 } ────│                       │                         │
  │                          │                       │                         │
  │── GET /waitroom/status ─▶│                       │                         │
  │◀── { status: "READY",  ─│  (scheduler released  │                         │
  │      token: "xyz" }      │   this user)          │                         │
  │                          │                       │                         │
  │── POST /hold (token) ──▶│── validate token ────▶│                         │
  │                          │── per-seat lock ─────▶│                         │
  │                          │                       │── initiateSeatHold ────▶│
  │◀── { holdGroupId } ─────│                       │                         │
```

#### Why This Solves the Contention Problem

| Without waiting room | With waiting room |
|---------------------|-------------------|
| 10,000 concurrent SET NX attempts | 100/sec SET NX attempts |
| High collision rate (many skip+retry) | Low collision rate (most succeed first try) |
| Redis under heavy load | Redis under predictable load |
| Unfair (fastest network wins) | Fair (FIFO by join time) |
| Users see random failures | Users see queue position, predictable wait |

#### Routing Decision: Backend-Driven

The client does NOT decide whether to use the waiting room. The backend decides transparently:

```
Client calls POST /api/booking/hold (same endpoint for all bookings)
    ↓
Backend checks: is bookingCategory == TATKAL && current time is 9:59 AM - 11:00 AM IST?
    ├── YES → returns 202 { status: "QUEUED", waitroomId: "abc", position: 342 }
    │         Client starts polling GET /api/booking/hold/status?waitroomId=abc
    │
    └── NO  → processes hold normally
              returns 200 { seatHoldId: "xyz" } or 409/503 on failure
```

**Why backend decides:**
- No hardcoded time windows in the client (fragile, timezone issues, clock skew)
- Window can be changed server-side without client deploy
- Can extend waiting room to non-tatkal trains under extreme demand (festival season, etc.)
- Single client code path — just handle 200 (success), 202 (queued), 409 (failed), 503 (retry)

#### Tatkal Window Configuration

| Parameter | Value |
|-----------|-------|
| Waiting room start | 9:59 AM IST (1 min before tatkal opens — allows queue buildup) |
| Tatkal booking opens | 10:00 AM IST (AC classes) |
| Waiting room end | 11:00 AM IST (after 1 hour, demand normalizes) |
| Non-AC tatkal opens | 11:00 AM IST (separate window, same mechanism) |

The 1-minute pre-open window (9:59 AM) ensures users who arrive early are already queued and released in order the moment tatkal opens, rather than all hitting simultaneously at 10:00:00.

#### Client Flow (Updated)

```
Client                    API Server               Redis                    Hold Logic
  │                          │                       │                         │
  │── POST /booking/hold ───▶│                       │                         │
  │                          │── check: tatkal +     │                         │
  │                          │   within window?      │                         │
  │                          │                       │                         │
  │  [Non-tatkal or outside window]                  │                         │
  │                          │── initiateSeatHold ──────────────────────────▶│
  │◀── 200 { seatHoldId } ──│                       │                         │
  │                          │                       │                         │
  │  [Tatkal within window]  │                       │                         │
  │                          │── ZADD waitroom ─────▶│                         │
  │◀── 202 { status:        │                       │                         │
  │     "QUEUED",            │                       │                         │
  │     waitroomId, pos }    │                       │                         │
  │                          │                       │                         │
  │── GET /hold/status ─────▶│── ZRANK ─────────────▶│                         │
  │◀── { status: "QUEUED",  │                       │                         │
  │      position: 42 }     │                       │                         │
  │                          │                       │                         │
  │── GET /hold/status ─────▶│── ZRANK ─────────────▶│                         │
  │◀── { status: "READY" } ─│   (position < released_count)                  │
  │                          │                       │                         │
  │── POST /hold/confirm ───▶│── validate token ────▶│                         │
  │  (waitroomId + payload)  │── ZREM (remove user) ▶│                         │
  │                          │── initiateSeatHold ──────────────────────────▶│
  │◀── 200 { seatHoldId } ──│                       │                         │
  │                          │                       │                         │
  │── proceed to payment ───▶│                       │                         │
```

#### Endpoints

| Endpoint | Method | Purpose | Side Effects |
|----------|--------|---------|--------------|
| `/api/booking/hold` | POST | Entry point — queues (202) during tatkal, or creates hold directly (200) | Writes to waitroom ZSET or creates seat_hold |
| `/api/booking/hold/status` | GET | Poll queue position — returns QUEUED (with position) or READY | None (pure read) |
| `/api/booking/hold/confirm` | POST | Validates user is READY, removes from queue, creates seat hold | Removes from ZSET, creates seat_hold |

#### REST Design Principles

- **GET /hold/status** — idempotent, no side effects. Safe to poll any number of times.
- **POST /hold** — state-changing (adds to queue or creates hold). Called once by client.
- **POST /hold/confirm** — state-changing (removes from queue + creates hold). Called once when READY.
- Seat hold creation only happens in POST endpoints, never in GET.

#### Confirm Endpoint Details

```
POST /api/booking/hold/confirm

Request body:
{
    waitroomId: "abc-123",
    userId: "user-uuid",
    trainId: "train-uuid",
    fromStation: "station-uuid",
    toStation: "station-uuid",
    journeyDate: "2026-06-12",
    bookingCategory: "TATKAL",
    passengers: [...]
}

Backend logic:
1. Check waitroom: is this user's position < released_count? (validate READY)
   - NO → 409 { "Not your turn yet" }
2. ZREM user from waitroom (atomic — prevents double-confirm)
   - If ZREM returns 0 → already confirmed or expired → 409
3. Call initiateSeatHold() → creates seat_hold (HELD/WAITLIST)
4. Return 200 { seatHoldId, waitlisted, ... }
```

#### Non-tatkal Flow (unchanged)

For non-tatkal bookings or outside the tatkal window, `POST /hold` creates the seat hold directly:
```
POST /api/booking/hold → 200 { seatHoldId: "xyz" }
```
The client never calls `/status` or `/confirm` — same single-step flow as before.

#### When to Activate

Mandatory for tatkal within the window. Can also be activated for:
- Any booking category if `concurrent_requests > threshold` for a train+date (tracked via Redis INCR)
- Festival special trains regardless of category
- Configurable per-train override (e.g., Rajdhani always uses waiting room)

#### Cleanup

- Waiting room sorted set: `EXPIRE waitroom:{trainId}:{date}` with TTL = end of day
- Booking tokens: expire via TTL (60s)
- Rate limiter keys: expire via TTL (2s)

#### Combined Approach 2 Summary

```
┌─────────────────────────────────────────────────────────────────────────┐
│                    Full Tatkal Flow                                       │
├─────────────────────────────────────────────────────────────────────────┤
│ 1. POST /booking/hold  — backend routes to waiting room or direct hold  │
│ 2. Waiting Room        — FIFO fairness, controlled release (100/sec)    │
│ 3. Rate Limiter        — safety net, prevents burst                     │
│ 4. Per-seat Redis Lock — fine-grained concurrency, no DB lock           │
│ 5. DB seat_hold        — source of truth with NOT EXISTS guard          │
│ 6. Payment             — after hold confirmed                            │
│ 7. Booking             — after payment confirmed                         │
└─────────────────────────────────────────────────────────────────────────┘

┌─────────────────────────────────────────────────────────────────────────┐
│                    General Booking Flow (outside tatkal window)           │
├─────────────────────────────────────────────────────────────────────────┤
│ 1. POST /booking/hold  — processes directly (no waiting room)           │
│ 2. Per-seat Redis Lock — fine-grained concurrency, no DB lock           │
│ 3. DB seat_hold        — source of truth with NOT EXISTS guard          │
│ 4. Payment             — after hold confirmed                            │
│ 5. Booking             — after payment confirmed                         │
└─────────────────────────────────────────────────────────────────────────┘
```

### Waitlist: Handling Seat Exhaustion Without Retry Loops

#### Problem Being Solved

When all seats are held/booked, users released from the waiting room would previously enter a
retry loop — polling, failing, waiting for holds to expire, racing with other users. This creates:
- Unfairness: later users could snipe freed seats before earlier users
- Wasted API calls: users polling repeatedly for a definitive answer
- Complex cooldown/retry logic

#### Solution: Waitlist Buffer

Allow booking beyond available seat capacity with a 10% waitlist buffer. Every user released from
the waiting room gets an immediate definitive answer — no retry needed.

```
Available seats: 578 (per coach type)
Waitlist buffer: 10% = 57 additional spots
Total allowed:   578 + 57 = 635 bookings
User #636+:      "Train fully booked" (dropped)
```

#### Release Decision (Updated)

```
User released from waiting room → attempt hold
    ├── Seats available           → status: CONFIRMED (seat assigned)
    ├── Seats full, waitlist open → status: WAITLIST (no seat assigned yet)
    └── Waitlist full             → status: FAILED ("Train fully booked")
```

No retry loops. No cooldowns. No fairness gaps. One attempt, one answer.

#### Waitlist Mechanics

**At booking time:**
- Waitlisted bookings are created immediately (booking + booking_detail with status = WAITLIST)
- No `seat_hold` row needed — no specific seat is reserved
- Payment is collected upfront (like IRCTC) — refunded if not promoted before journey date
- `waitlist_number` column tracks promotion order (FIFO)

**On cancellation of a confirmed booking:**
- First waitlisted user (lowest `waitlist_number`) gets promoted
- `booking_detail.status`: WAITLIST → CONFIRMED
- Freed seat is assigned to the promoted user
- User is notified (future: push notification / email)

**If waitlisted user is not promoted before journey:**
- Auto-cancel the booking
- Full refund initiated
- Scheduled job runs 4 hours before departure to auto-cancel remaining waitlist

#### Capacity Tracking

```
Redis counter for fast availability check:
  confirmed_count:{trainId}:{date}:{coachType}  → count of CONFIRMED bookings
  waitlist_count:{trainId}:{date}:{coachType}   → count of WAITLIST bookings
  total_seats:{trainId}:{coachType}             → total capacity

Available = total_seats - confirmed_count
Waitlist remaining = (total_seats * 0.10) - waitlist_count
```

Decision logic:
```
if confirmed_count < total_seats:
    → CONFIRMED (assign seat via Redis lock + seat_hold flow)
elif waitlist_count < total_seats * 0.10:
    → WAITLIST (create booking directly, no seat_hold needed)
else:
    → FAILED ("Train fully booked")
```

#### Waitlist Promotion Flow

```
Confirmed user cancels seat
    ↓
Trigger: UPDATE booking_detail SET status = 'CANCELLED'
    ↓
Find next waitlisted user: SELECT ... WHERE status = 'WAITLIST' ORDER BY waitlist_number LIMIT 1
    ↓
Assign freed seat: UPDATE booking_detail SET status = 'CONFIRMED', seat_id = {freed_seat}
    ↓
Decrement waitlist_count, keep confirmed_count same (one out, one in)
```

#### Schema Changes Required

```sql
-- Add waitlist_number to booking_detail
ALTER TABLE booking_detail ADD COLUMN waitlist_number INTEGER;

-- Index for fast promotion lookup
CREATE INDEX idx_booking_detail_waitlist
    ON booking_detail (booking_id, status, waitlist_number)
    WHERE status = 'WAITLIST';
```

#### How This Eliminates the Retry Problem

| Scenario | Before (retry-based) | After (waitlist) |
|----------|---------------------|------------------|
| User #60 released, no seats | "Waiting, retry in 30s" → poll → poll → maybe get seat | "You are waitlisted at #2" → definitive |
| User #70 released after #60 | Could steal seat during #60's cooldown | Gets waitlist #3, can only be promoted after #2 |
| Seat frees up | Race between all retry users | Promotion strictly by waitlist_number |
| All seats gone permanently | User stuck in retry loop until timeout | "Train fully booked" immediately |

#### Updated Tatkal Flow with Waitlist

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                    Full Tatkal Flow (with Waitlist)                           │
├─────────────────────────────────────────────────────────────────────────────┤
│ 1. POST /booking/hold   — backend routes to waiting room                    │
│ 2. Waiting Room         — FIFO fairness, time-based release (100/sec)       │
│ 3. Hold attempt on poll — when user's turn arrives:                         │
│    a. Seats available   → Per-seat Redis Lock → seat_hold → CONFIRMED       │
│    b. Seats full        → Waitlist (if buffer available) → WAITLIST          │
│    c. Waitlist full     → FAILED ("Train fully booked")                     │
│ 4. Payment              — collected for both CONFIRMED and WAITLIST          │
│ 5. Booking              — created immediately for both statuses              │
│ 6. Promotion            — on cancellation, WAITLIST → CONFIRMED (auto)      │
│ 7. Auto-cancel          — unserved waitlist cancelled 4hrs before departure  │
└─────────────────────────────────────────────────────────────────────────────┘
```

---

### Critical Review

#### Strengths
- "Belt and suspenders" pattern: Redis `SET NX` for speed + PostgreSQL `NOT EXISTS` for correctness. If Redis and DB drift, DB rejects the phantom hold.
- Fetching 2x candidates absorbs lock collisions without a DB round-trip. Skip-and-continue loop handles moderate contention efficiently.
- Conditional waiting room activation avoids adding latency to 90%+ of non-contended trains.
- 4-layer architecture (waiting room → rate limiter → per-seat lock → DB guard) addresses distinct concerns — removing any one creates a real problem.
- Token-based bypass prevention stops scrapers/bots from skipping the queue.

#### Flaws

**1. Single-node SET NX is not safe without Redlock:** If Redis master fails after SET but before replication, a second client acquires the same lock on the promoted replica. Two users believe they hold the same seat. The DB `NOT EXISTS` guard catches this, but one user gets a failure after believing they succeeded.

**2. 5-minute phantom lock window on crash:** If a pod crashes after acquiring Redis locks but before writing to PostgreSQL, those seats are locked for 5 minutes with no holder and no `seat_hold` row in DB. During tatkal, 5 minutes of phantom locks on popular seats is significant. No mechanism to detect and release orphaned locks (locks without corresponding `seat_hold` rows).

**3. Segment-aware availability query still hits PostgreSQL:** The hold flow still queries DB with complex joins (`booking_detail` + `station_train.station_order` + segment overlap). With 100 concurrent requests/sec (rate limiter ceiling), that is 100 concurrent complex queries. Write contention is solved but read contention is unaddressed.

**4. Waiting room uses wall-clock timestamps — unfair under clock skew:** `ZADD waitroom:{trainId}:{date} {timestamp} {userId}` where timestamp comes from the application server. If two pods have 100ms clock skew, users on the "slow" pod consistently get worse queue positions. Under tatkal where fairness is legally/reputationally critical, this matters. Should use a Redis-generated sequence (INCR counter) for the score instead.

**5. Scheduler releases users into certain failure:** Releases at 100/sec regardless of remaining availability. If 578 seats are held after 6 seconds, the remaining 9,400 users are released into guaranteed failure. A smarter scheduler should stop releasing once holds = available seats and proactively inform remaining users the train is full.

**6. Rate limiter has burst boundary bug:** `INCR rate:{trainId}:{date}:{second}` allows N requests per second. But N requests at T=0.99 and N at T=1.01 = 2N requests in 200ms while both second-buckets are under the limit. A sliding window or proper token bucket with fractional refill is needed.

#### Missing Pieces

- **Redis failure fallback:** If Redis goes down, the entire booking path halts. No circuit breaker to degrade to DB-level locking (the original approach). Need Redis Cluster/Sentinel topology for HA.
- **Redis memory capacity planning:** Waiting room ZSETs (~30GB peak) + seat locks (~15GB) + tokens/rate limiters = ~45GB+ Redis memory. Requires multi-node Redis Cluster — roughly $2-3K/month on cloud, permanent cost for a problem in a 30-minute daily window.
- **Partial failure during DB INSERT loop:** After locking 5 seats in Redis and inserting seat_hold rows — if INSERT for seat 3 fails (NOT EXISTS guard), what happens to already-inserted rows for seats 1 and 2? Transaction boundary around the INSERT loop is unspecified.
- **Token theft/replay:** Token check is `SET booking_token:{userId}:{trainId} NX EX 60` — but what IS the token value? If the check is just "does key exist," any request with the correct userId can proceed. Needs a random secret value validated on use.
- **Crash recovery:** Pod crashes after acquiring Redis locks + inserting 3 of 5 seat_hold rows = 2 seats phantom-locked for 5 min + 3 partial seat_hold rows (if not in a single transaction). Not data loss but causes unnecessary failures under peak load.
- **Observability:** No concrete metrics for waiting room depth per train, scheduler drain rate, token conversion rate, orphaned lock detection, or Redis memory alerts.

---

## Approach 3: Pre-materialized Seat Status (Evaluated and Rejected)

### The Idea

Redesign the data model so each bookable seat is a pre-created row with a status field. Instead of computing availability by joining `booking_detail` against `seat` and `coach`, you'd have a flat table where each row represents a seat for a specific journey date:

```sql
CREATE TABLE seat_instance (
    id UUID PRIMARY KEY,
    seat_id UUID REFERENCES seat(id),
    train_id UUID REFERENCES train(id),
    journey_date DATE NOT NULL,
    coach_type VARCHAR(10) NOT NULL,
    status VARCHAR(10) NOT NULL DEFAULT 'AVAILABLE'
        CHECK (status IN ('AVAILABLE', 'HELD', 'BOOKED', 'CANCELLED'))
);
```

A scheduled job creates rows 60-90 days in advance. Booking becomes:

```sql
UPDATE seat_instance SET status = 'BOOKED'
WHERE id = ? AND status = 'AVAILABLE'
```

Atomic, no joins, no subqueries. The UPDATE itself is the lock.

### What It Solves

- Availability check becomes a simple COUNT with a WHERE filter — no joins
- No `FOR UPDATE` on coach rows — each seat is independently lockable
- No `booking_detail` subquery to compute what's occupied
- Booking is a single UPDATE statement

### Why It Was Rejected: Segment-based Booking

Indian railways supports segment-based seat sharing. A seat booked from Delhi (station 1) to Agra (station 4) is available for passengers boarding at Agra (station 4) to Jaipur (station 7). This is fundamental to how IRCTC maximizes seat utilization on long routes.

**The problem:** A seat's availability depends on *which segment* you're asking about. A single `status` column cannot represent this:

- Seat 42 is `BOOKED` for stations 1→4
- Seat 42 is `AVAILABLE` for stations 4→7
- Seat 42 is `UNAVAILABLE` for stations 2→5 (overlaps with existing booking)

There is no single status value that captures this. The availability of a seat is a function of the requested boarding/arrival stations relative to existing bookings.

### Alternatives Considered Within This Approach

**A) One row per seat per journey date (ignore segments):**
- Simple but wastes capacity. A seat booked for 3 of 7 stations is blocked for the entire route.
- Unacceptable for Indian railways where segment sharing is a core feature.

**B) One row per seat per segment pair per journey date:**
- For a train with 7 stations: 7×6/2 = 21 segment combinations per seat
- 578 seats × 21 segments × 90 days = ~10.9 million rows per train
- 3000 trains = ~32 billion rows. Not viable.

**C) Redis bitmap per seat (bit per station):**
- Key: `seat_booking:{seatId}:{trainId}:{date}` → bitfield where each bit = a station
- Booking Delhi(1)→Agra(4) sets bits 1,2,3
- Check availability for Agra(4)→Jaipur(7) = verify bits 4,5,6 are zero
- Problem: 578 seats × 3000 trains × 60 days = ~104 million Redis keys
- Problem: Must stay in sync with DB on every booking, cancellation, hold, and hold-expiry — dual source of truth that can drift

### Conclusion

Pre-materialization works well for systems with non-overlapping resource allocation (hotel rooms, movie seats, parking spots). It breaks down when the same resource can be partially allocated to multiple consumers based on time/segment overlap.

The current model — where availability is computed at query time from `booking_detail` + `station_order` — correctly handles segment overlap by design. The performance problem is better solved by caching the read path (Redis availability cache) and reducing write contention (Approach 2: per-seat locks + waiting room) rather than restructuring the data model.

### Key Takeaway

The `booking` table's `boarding_station` + `arrival_station` combined with `station_train.station_order` is not incidental complexity — it's the minimal representation needed for segment-aware seat sharing. Any approach that tries to flatten this into a per-seat status loses this capability.
