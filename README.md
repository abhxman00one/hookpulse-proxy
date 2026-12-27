# HookPulse

A lightweight, self-hosted **Webhook Inspector & Auto-Retry Proxy** built with **Java 21**, **Spring Boot 3.4**, **PostgreSQL**, and **OkHttp**.

HookPulse accepts incoming webhooks immediately with `200 OK` (so providers like Stripe, Razorpay, or Wise don't time out), persists the raw payload and headers, forwards them asynchronously to your target URL, retries failures with exponential backoff, and gives you a clean light/dark dashboard to inspect payloads and replay deliveries in one click.

![HookPulse Dashboard](docs/dashboard.png)

---

## Features

- **Fast ingestion:** `POST /ingest/{routeKey}` persists the raw body and headers as `PENDING` and responds immediately with an `eventId`.
- **Async forwarding:** Delivers webhooks outside database transactions using a bounded `ThreadPoolTaskExecutor` and `OkHttpClient` with configurable timeouts.
- **Safe header & body handling:** Strips hop-by-hop headers, skips malformed headers cleanly, adds `X-HookPulse-Event-Id` / `X-HookPulse-Attempt`, and streams response bodies with a 16 KB cap.
- **Exponential backoff retries:** Automatically schedules failed deliveries (`30s -> 2m -> 10m -> 30m -> 1h`) and moves exhausted events to `DEAD_LETTER`.
- **Multi-instance safe polling:** `RetryScheduler` claims due events atomically with PostgreSQL `FOR UPDATE SKIP LOCKED`, marks them `PENDING`, and dispatches after commit so multiple replicas never double-send.
- **1-click replay:** Re-send any webhook immediately via the dashboard or `POST /api/events/{id}/replay`.
- **Dashboard UI:** Clean light (default) and dark mode with live 5s auto-refresh, KPI strip, status tabs, search, copyable ingest URLs, tabbed JSON inspector drawer, and keyboard shortcuts (`/`, `R`, `N`, `T`).
- **HMAC signature verification:** When a route has a `signingSecret`, HookPulse verifies incoming signatures using constant-time HMAC-SHA256 for **Stripe** (`Stripe-Signature`), **Razorpay** (`X-Razorpay-Signature`), **GitHub** (`X-Hub-Signature-256`), **Wise** (`X-Wise-Signature`), and generic headers (`X-Signature-SHA256` / `X-HookPulse-Signature`). Invalid signatures are saved with `SIG FAIL` (`DEAD_LETTER`) and rejected with `401 Unauthorized` without forwarding.
- **SSRF guardrails:** Rejects routes and outbound deliveries targeting loopback, private RFC1918, link-local (`169.254.169.254`), CGNAT, or IPv6 unique-local addresses, and disables HTTP redirects (`HOOKPULSE_ALLOW_PRIVATE_TARGETS=false` by default).
- **Optional API key auth:** Set `HOOKPULSE_API_KEY` to protect `/api/**` with `X-API-Key` or `Authorization: Bearer <key>` while keeping `/ingest/**` public for providers. The dashboard prompts for the key on `401` and saves it locally.
- **Dead-letter alerts:** Optionally set `HOOKPULSE_DEAD_LETTER_WEBHOOK_URL` to notify Slack, Discord, or any webhook receiver when an event moves to `DEAD_LETTER`.
- **Health endpoint:** Spring Boot Actuator exposes `/actuator/health` for Docker and Kubernetes readiness probes.
- **GitHub Actions CI:** Runs `./mvnw test` and verifies the Docker image build on every push and pull request.
- **OpenAPI / Swagger UI:** Interactive API docs at `/swagger-ui.html`.

---

## How It Works

```text
Webhook Provider (Stripe / Razorpay / GitHub / etc.)
          │
          ▼  POST /ingest/{routeKey}
   ┌──────────────┐     200 OK { eventId }
   │  HookPulse   │────────────────────────► Provider
   └──────┬───────┘
          │ 1. Persist PENDING event (PostgreSQL)
          │ 2. After commit → dispatch async worker
          ▼
   ┌──────────────┐     HTTP POST (raw body + safe headers)
   │   Delivery   │────────────────────────────────────────► Target URL
   │   Service    │◄──────────────────────────────────────── 2xx / 5xx / timeout
   └──────┬───────┘
          │ Log DeliveryAttempt (status, latency, body/error)
          │ On failure → RETRYING (next_retry_at) or DEAD_LETTER
          ▼
   ┌──────────────┐
   │RetryScheduler│  Polls due RETRYING events every 10s
   └──────────────┘
```

---

## Project Layout

```text
hookpulse-proxy/
├── docker-compose.yml            # PostgreSQL 16 service
├── .env.example                  # Environment variable template
├── LICENSE                       # MIT License
├── SECURITY.md                   # Disclosure policy & hardening notes
├── CONTRIBUTING.md               # Contributor & dev workflow guide
├── frontend/
│   └── index.html                # Single-page light/dark dashboard
└── backend/
    ├── pom.xml                   # Maven config (Java 21, Spring Boot 3.4.5)
    ├── mvnw / mvnw.cmd           # Maven Wrapper
    └── src/
        ├── main/java/com/hookpulse/
        │   ├── config/           # OkHttp, Async executor, CORS, OpenAPI
        │   ├── controller/       # Ingest, Route, and Event REST controllers
        │   ├── dto/              # Java record request/response DTOs
        │   ├── entity/           # WebhookRoute, WebhookEvent, DeliveryAttempt
        │   ├── exception/        # Global exception handler
        │   ├── repository/       # Spring Data JPA repositories
        │   ├── scheduler/        # RetryScheduler
        │   └── service/          # Ingest, Delivery, Route, Event services
        ├── main/resources/
        │   ├── application.yml
        │   ├── db/migration/V1__init_schema.sql
        │   └── static/index.html # Dashboard served at http://localhost:9081/
        └── test/java/com/hookpulse/service/
```

---

## Quick Start

### Prerequisites
- **Java 21+**
- **PostgreSQL 14+** (local install or Docker)

### 1. Start PostgreSQL

**With Docker Compose:**
```bash
cp .env.example .env
docker compose up -d
```

**Or with an existing local PostgreSQL instance:**
```bash
psql -h localhost -d postgres -c "CREATE ROLE hookpulse WITH LOGIN PASSWORD 'hookpulse';"
psql -h localhost -d postgres -c "CREATE DATABASE hookpulse OWNER hookpulse;"
```

### 2. Run HookPulse

```bash
cd backend
./mvnw spring-boot:run
```

Flyway runs `V1__init_schema.sql` automatically on startup.

- **Dashboard:** http://localhost:9081
- **Swagger UI:** http://localhost:9081/swagger-ui.html
- **OpenAPI JSON:** http://localhost:9081/v3/api-docs

---

## Configuration

All settings can be overridden with environment variables (see [`.env.example`](.env.example)):

| Variable | Default | Description |
|----------|---------|-------------|
| `SERVER_PORT` | `9081` | HTTP port for the backend and dashboard |
| `DB_HOST` | `localhost` | PostgreSQL host |
| `DB_PORT` | `5432` | PostgreSQL port |
| `DB_NAME` | `hookpulse` | Database name |
| `DB_USER` | `hookpulse` | Database username |
| `DB_PASSWORD` | `hookpulse` | Database password |
| `HOOKPULSE_HTTP_CONNECT_TIMEOUT_MS` | `5000` | Outbound OkHttp connect timeout (ms) |
| `HOOKPULSE_HTTP_READ_TIMEOUT_MS` | `15000` | Outbound OkHttp read timeout (ms) |
| `HOOKPULSE_HTTP_WRITE_TIMEOUT_MS` | `15000` | Outbound OkHttp write timeout (ms) |
| `HOOKPULSE_DEFAULT_MAX_RETRIES` | `5` | Default retry limit for new routes |
| `HOOKPULSE_RETRY_POLL_INTERVAL_MS` | `10000` | Delay between `RetryScheduler` polls (ms) |
| `HOOKPULSE_ALLOW_PRIVATE_TARGETS` | `false` | Set `true` only for local dev to allow forwarding to `localhost`/private IPs |
| `HOOKPULSE_API_KEY` | *(blank)* | Optional API key to protect `/api/**` (`X-API-Key` or `Bearer` token) |
| `HOOKPULSE_DEAD_LETTER_WEBHOOK_URL` | *(blank)* | Optional Slack/Discord/webhook URL notified on `DEAD_LETTER` |

---

## API Overview

| Method | Endpoint | Description |
|--------|----------|-------------|
| `POST` | `/ingest/{routeKey}` | Public webhook receiver. Saves payload & headers as `PENDING`, triggers async delivery. |
| `GET` | `/api/routes` | List configured routes. |
| `POST` | `/api/routes` | Create a route (auto-generates `routeKey` if omitted). |
| `DELETE` | `/api/routes/{id}` | Delete a route and its events. |
| `GET` | `/api/events?routeId=&status=&page=0&size=25` | Paginated events list, newest first. |
| `GET` | `/api/events/stats` | Total, delivered %, retrying, pending, and dead-letter counts. |
| `GET` | `/api/events/{id}` | Full event detail with payload, headers, and attempt history. |
| `POST` | `/api/events/{id}/replay` | Immediately re-attempt delivery and record a new attempt. |

### Retry Schedule

When a target returns a non-`2xx` status, times out, or fails to connect:

1. Failure 1 → retry in **30s**
2. Failure 2 → retry in **2m**
3. Failure 3 → retry in **10m**
4. Failure 4 → retry in **30m**
5. Failure 5+ → retry in **1h**

Once `attempt_count >= max_retries`, the event status changes to `DEAD_LETTER`.

---

## Quick Verification with `curl`

Create a route:
```bash
curl -s -X POST http://localhost:9081/api/routes \
  -H "Content-Type: application/json" \
  -d '{
    "name": "Stripe Test",
    "routeKey": "stripe-test",
    "targetUrl": "https://httpbin.org/post",
    "maxRetries": 5
  }'
```

Send a sample webhook:
```bash
curl -i -X POST http://localhost:9081/ingest/stripe-test \
  -H "Content-Type: application/json" \
  -H "X-Stripe-Signature: t=1735300000,v1=demo" \
  -d '{"id":"evt_1001","type":"payment_intent.succeeded","amount":4999}'
```

Replay an event:
```bash
curl -s -X POST "http://localhost:9081/api/events/<EVENT_ID>/replay"
```

Test retry & dead-letter by creating a route pointing to `https://httpbin.org/status/500` with `"maxRetries": 2`, sending a payload, and watching it transition from `RETRYING` (`1/2`) to `DEAD_LETTER` (`2/2`) after ~30–40 seconds.

---

## Running Tests

```bash
cd backend
./mvnw test
```

---

## Security & Production Notes

This MVP is intended for local and internal use. Before exposing it publicly, review [SECURITY.md](SECURITY.md) — in particular, adding authentication for `/api/**`, SSRF protection for `targetUrl`, rate limiting, and HTTPS termination.

## Roadmap

- Persistent webhook signature verification audit log & replay filters
- OIDC / SSO option for multi-user teams
- Outbound rate limiting per route

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md).

## License

Released under the [MIT License](LICENSE). Copyright (c) 2026 Abhishek Sharma.
