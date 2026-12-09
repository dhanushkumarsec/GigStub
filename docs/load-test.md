# GigStub Load & Concurrency Test Report

## 1. 100-Thread Contention Verification (JUnit 5 + Testcontainers)

Executed via `./mvnw test` (`SeatBookingConcurrencyTest`) against ephemeral **PostgreSQL 16** (`postgres:16-alpine`) and **Redis 7** (`redis:7-alpine`) containers:

| Scenario | Threads | Expected Outcome | Verified Result |
| :--- | :---: | :--- | :--- |
| **100 distinct users racing to hold + book the same seat** | 100 | 1 confirmed booking, 99 conflicts (`409`), 0 unexpected errors | **Pass** (`successes = 1`, `conflicts = 99`, `unexpectedErrors = 0`, 1 `CONFIRMED` ticket in `tickets`) |
| **100 concurrent `confirmBooking` calls by same hold owner (DB safety-net race)** | 100 | PostgreSQL partial unique index `uq_tickets_active_event_seat` admits 1 winner, 99 conflicts (`409`) | **Pass** (`successes = 1`, `conflicts = 99`, `unexpectedErrors = 0`) |

---

## 2. k6 Load Test (`k6/hold-and-book.js`)

### Environment & Configuration
- **App Runtime**: `eclipse-temurin:21-jre-alpine` container (`gigstub-backend-0.1.0.jar`)
- **Backing Services**: Docker Compose `postgres:16-alpine` + `redis:7-alpine`
- **Load Generator**: `grafana/k6:latest` on `gigstub_default` bridge network
- **Script**: [`k6/hold-and-book.js`](../k6/hold-and-book.js)
- **Traffic Profile**: 3-stage `ramping-vus` scenario over 40s (+ graceful ramp-down, 46.2s total):
  - `10s` ramp `5 → 25 VUs`
  - `20s` ramp `25 → 50 VUs`
  - `10s` ramp `50 → 0 VUs`
- **User Pool**: 40 registered test accounts (`USER_POOL_SIZE=40`), with default rate limits (`RATE_LIMIT_HOLD_PER_MIN=30`, `RATE_LIMIT_BOOK_PER_MIN=10`) active.

### How to Re-run
```bash
# With app, postgres, and redis running on gigstub_default network:
docker run --rm --network gigstub_default \
  -e BASE_URL=http://app:8080 \
  -v "$(pwd)/k6:/scripts" \
  grafana/k6 run /scripts/hold-and-book.js
```

### Observed Results
| Metric | Result | Threshold | Status |
| :--- | :--- | :--- | :---: |
| **Total HTTP Requests** | `7,002` (`151.42 req/s`) | — | — |
| **Total Iterations** | `2,486` (`53.76 iter/s`) | — | — |
| **Seat Map Checks (`200`)** | `2,486 / 2,486` (`100.00%`) | `100%` | Pass |
| **Unexpected Failure Rate** | `0.00%` (`0 / 2,486`) | `< 1%` | Pass |
| **HTTP Unexpected Failures** | `0.00%` (`0 / 7,002`) | — | Pass |
| **Hold Latency (`POST /holds`)** | avg `10.31ms`, med `6.47ms`, p90 `22.08ms`, **p95 `29.52ms`**, max `211.30ms` | `p(95) < 250ms` | Pass |
| **Booking Latency (`POST /bookings`)** | avg `23.86ms`, med `7.64ms`, p90 `63.17ms`, **p95 `79.16ms`**, max `282.00ms` | `p(95) < 500ms` | Pass |
| **All HTTP Duration** | avg `13.30ms`, med `7.27ms`, p90 `27.70ms`, p95 `45.09ms`, max `813.44ms` | — | — |
| **Confirmed Bookings** | `399` (`8.63/s`) | — | — |
| **Seat Contention Conflicts (`409`)** | `7` (`0.15/s`) | — | — |
| **Rate-Limited Responses (`429`)** | `2,080` (`44.98/s`) | — | — |

### Key Takeaways
1. **Redis NX Lua holds & TTL refresh** sustained sub-30ms `p95` latency (`29.52ms`) under 50 concurrent virtual users.
2. **Two-phase transactional checkout + mock payment** sustained `p95` `79.16ms` across PostgreSQL + Redis without deadlocks or double-bookings.
3. **Redis sliding-window rate limiter** enforced per-user quotas (`429 Too Many Requests`) under burst load (`2,080` throttled attempts) with zero `5xx` errors (`0.00%` unexpected failure rate).
