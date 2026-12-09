# GigStub — Concurrent Event & Concert Ticket Box Office

GigStub is a full-stack event and concert ticket booking platform built to guarantee **zero double-bookings under high concurrency**, wrapped in a screen-printed gig-poster and perforated paper-stub interface for live music across Chennai, Bengaluru, and Hyderabad.

---

## Architecture

```mermaid
flowchart LR
    Browser["React + Vite SPA<br/>(CSS Modules · SSE · QR SVG)"]
    Proxy["Nginx / Vite Proxy"]
    API["Spring Boot 3 API<br/>(Java 21 · JPA · Security)"]
    Redis["Redis 7<br/>• SET NX EX 300 Holds<br/>• Sliding-Window Rate Limiter<br/>• Pub/Sub Seat Stream"]
    PG["PostgreSQL 16<br/>• Flyway Migrations<br/>• Partial Unique Index<br/>(event_id, seat_id)"]
    Pay["MockPaymentGateway<br/>(Idempotent Charge Ledger)"]
    Job["BookingReconciliationJob<br/>(30s Scheduled Sweeper)"]

    Browser -->|"REST + JWT / SSE"| Proxy
    Proxy --> API
    API <-->|"Lua NX / MGET / ZSET / PubSub"| Redis
    API <-->|"2-Phase Tx + UNIQUE Safety Net"| PG
    API <-->|"Idempotency-Key"| Pay
    Job -->|"Expire Stale PENDING"| PG
    Job -->|"Release & Broadcast"| Redis
```

### Concurrency & Payment Flow

```mermaid
sequenceDiagram
    actor User
    participant API as Spring Boot API
    participant Redis as Redis 7
    participant PG as PostgreSQL 16
    participant GW as MockPaymentGateway

    User->>API: POST /api/events/{id}/holds (seatId)
    API->>Redis: Lua ZSET rate limit + SET hold:event:seat NX EX 300
    Redis-->>API: OK (refreshes TTL on user's held seats for event)
    API->>Redis: PUBLISH gigstub:seat-updates:{eventId} (HELD)
    API-->>User: 200 OK (expiresInSeconds: 300)

    User->>API: POST /api/bookings (Idempotency-Key, seatIds)
    API->>PG: Check (user_id, idempotency_key) fast-path
    API->>PG: Tx 1: Re-verify Redis holds + INSERT PENDING booking/tickets/payment + FLUSH
    Note over PG: uq_tickets_active_event_seat rejects any duplicate (event_id, seat_id)
    API->>GW: charge(idempotencyKey, totalPaise, token)
    API->>PG: Tx 2: Mark CONFIRMED + SUCCEEDED (or FAILED)
    API->>Redis: DEL user's hold keys + PUBLISH (BOOKED / RELEASED)
    API-->>User: 201 Created (Booking + signed QR payloads)
```

---

## Key Engineering Decisions

1. **Immediate Redis NX Hold with Shared 5-Minute TTL Refresh**: Clicking a free seat acquires `hold:event:{eventId}:seat:{seatId}` atomically with `SET ... NX EX 300` via a Redis Lua script (max 6 seats per user per event). Adding another seat refreshes the 5-minute TTL across all seats held by that user for that event; clicking an owned seat releases it.
2. **PostgreSQL Partial Unique Index (`uq_tickets_active_event_seat`)**: `CREATE UNIQUE INDEX uq_tickets_active_event_seat ON tickets (event_id, seat_id) WHERE status IN ('PENDING', 'CONFIRMED')` acts as the storage-level safety net preventing double-bookings while preserving `CANCELLED`, `FAILED`, and `EXPIRED` ticket history and allowing cancelled seats to be re-booked.
3. **Two-Phase Checkout Outside DB Lock + Idempotency Key**: DB Transaction 1 verifies Redis holds and inserts `PENDING` rows (claiming the partial unique index), `MockPaymentGateway.charge(...)` runs outside the DB transaction with idempotency deduplication, and DB Transaction 2 finalizes `CONFIRMED` or `FAILED`. Retrying with the same `Idempotency-Key` returns the exact prior result without double-charging.
4. **Reconciliation Scheduler**: `BookingReconciliationJob` sweeps `PENDING` bookings past `expires_at` every 30s, marks them `EXPIRED`, marks `INITIATED` payments `FAILED`, cleans up Redis holds, and pushes `RELEASED` SSE events.
5. **Live Seat Updates via SSE + Redis Pub/Sub**: `GET /api/events/{eventId}/seats/stream` streams real-time `HELD`, `BOOKED`, and `RELEASED` events through Redis `PatternTopic("gigstub:seat-updates:*")` so multi-instance deployments stay synchronized.
6. **Redis Sliding-Window Rate Limiter**: Atomic ZSET Lua script enforces configurable per-user limits (`RATE_LIMIT_HOLD_PER_MIN=30`, `RATE_LIMIT_BOOK_PER_MIN=10`), returning `429 Too Many Requests` with `Retry-After`.
7. **Deterministic Mock Payment Tokens**: Use `tok_visa_4242` (default, succeeds), `tok_fail` (declines with `402` and immediately frees seats), or `tok_timeout` (returns `504` leaving `PENDING` for the reconciliation scheduler).

---

## Stack

- **Backend**: Java 21, Spring Boot 3.4, Spring Data JPA, Spring Security (JWT), Flyway, PostgreSQL 16, Redis 7, SpringDoc OpenAPI
- **Frontend**: React 18, TypeScript, Vite, React Router, TanStack Query, CSS Modules, `qrcode` (SVG)
- **Infra & Testing**: Docker Compose, GitHub Actions CI, JUnit 5 + Testcontainers, Grafana k6

---

## Setup & Running Locally

### 1. Environment Variables

```bash
cp .env.example .env
```

Update `JWT_SECRET` and `QR_SIGNING_SECRET` in `.env` for non-local deployments.

### 2. Run Everything with Docker Compose

```bash
docker compose up --build -d
# Verify Flyway seed data (10 events, 6 venues, 2 demo accounts):
./scripts/seed.sh        # macOS / Linux
# or .\scripts\seed.ps1  # Windows PowerShell
```

- **Frontend**: http://localhost:3000
- **Backend API**: http://localhost:8080
- **Swagger UI**: http://localhost:8080/swagger-ui.html
- **OpenAPI Spec**: http://localhost:8080/v3/api-docs

### 3. Local Development (Hot Reload)

Start backing services only:

```bash
docker compose up -d postgres redis
```

Run backend (`backend/`):

```bash
cd backend
./mvnw spring-boot:run
```

Run frontend (`frontend/`):

```bash
cd frontend
npm install
npm run dev
```

Frontend dev server runs at http://localhost:5173 and proxies `/api` to `localhost:8080`.

### Seeded Demo Accounts

| Role | Email | Password |
| :--- | :--- | :--- |
| `USER` | `fan@gigstub.in` | `Fan@GigStub2026!` |
| `ADMIN` | `admin@gigstub.in` | `Admin@GigStub2026!` |

---

## API Reference

| Method | Endpoint | Auth | Description |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/auth/register` | Public | Register a `USER` account and return JWT |
| `POST` | `/api/auth/login` | Public | Authenticate and return JWT |
| `GET` | `/api/auth/me` | Bearer | Current user profile |
| `GET` | `/api/events` | Public | Search & filter events (`q`, `city`, `fromDate`, `toDate`, `page`, `size`) |
| `GET` | `/api/events/{idOrSlug}` | Public | Event detail with venue sections & INR price tiers |
| `GET` | `/api/venues` | Public | List venues and section metadata |
| `GET` | `/api/events/{eventId}/seats` | Optional | Live seat map (`FREE`, `HELD`, `BOOKED`, `MINE`) + TTL |
| `GET` | `/api/events/{eventId}/seats/stream` | Public | SSE stream of real-time seat state changes |
| `POST` | `/api/events/{eventId}/holds` | Bearer | Acquire/refresh 5-min Redis NX seat hold (rate-limited) |
| `DELETE` | `/api/events/{eventId}/holds/{seatId}` | Bearer | Release held seat owned by caller |
| `POST` | `/api/bookings` | Bearer | Confirm holds + idempotent payment (`Idempotency-Key` header) |
| `GET` | `/api/bookings/me` | Bearer | User's bookings and QR ticket stubs |
| `POST` | `/api/bookings/{bookingId}/cancel` | Bearer | Cancel whole confirmed booking & refund |
| `POST` | `/api/tickets/{ticketId}/cancel` | Bearer | Cancel single ticket & free its seat |
| `POST` | `/api/admin/venues` | `ADMIN` | Create venue with sections & seat grid |
| `POST` | `/api/admin/events` | `ADMIN` | Create event with section INR price tiers |
| `GET` | `/api/admin/events` | `ADMIN` | List all events across all statuses |
| `PATCH` | `/api/admin/events/{eventId}/status` | `ADMIN` | Update event status (`DRAFT`, `PUBLISHED`, `CANCELLED`) |
| `GET` | `/api/admin/sales` | `ADMIN` | Sales KPIs & per-event revenue breakdown |

---

## Tests & Load Testing

### Run JUnit 5 + Testcontainers Suite

```bash
cd backend
./mvnw test -B
```

> **Windows Docker Desktop Note**: If Testcontainers cannot auto-detect the named pipe, set `DOCKER_HOST=npipe:////./pipe/dockerDesktopLinuxEngine` before running `./mvnw test`.

Includes:
- `GigStubPhase1Tests`: Flyway schema & seed verification + Hibernate validation
- `GigStubPhase2Tests`: Auth, event search/filtering/pagination, Admin RBAC
- `GigStubPhase3Tests`: Holds, idempotency, payment failure, timeout reconciliation, cancellations, 429 rate limiting
- `SeatBookingConcurrencyTest`: 100 threads racing on the exact same seat (both full hold+book flow and DB partial-unique-index race) — exactly 1 succeeds

### Run k6 Load Test

See [`docs/load-test.md`](./docs/load-test.md) for the verified k6 run results (`7,002` requests, `0.00%` unexpected failures, `p95` hold `29.52ms`, `p95` booking `79.16ms`).
