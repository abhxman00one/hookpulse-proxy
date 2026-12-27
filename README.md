# HookPulse

[![CI](https://github.com/abhxman00one/hookpulse-proxy/actions/workflows/ci.yml/badge.svg)](https://github.com/abhxman00one/hookpulse-proxy/actions/workflows/ci.yml)
[![Java 21](https://img.shields.io/badge/Java-21-007396?logo=openjdk&logoColor=white)](https://adoptium.net/)
[![Spring Boot 3.4](https://img.shields.io/badge/Spring%20Boot-3.4.5-6DB33F?logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

A lightweight, self-hosted **Webhook Inspector & Auto-Retry Proxy** built with **Java 21**, **Spring Boot 3.4**, **PostgreSQL**, and **OkHttp**.

HookPulse acknowledges incoming webhooks immediately with `200 OK` (so providers like Stripe, Razorpay, or Wise never time out), persists the raw payload and headers in PostgreSQL, forwards them asynchronously to your target URL, retries failures with exponential backoff, and gives you a clean light/dark dashboard for inspection and one-click replay.

![HookPulse Dashboard](docs/dashboard.png)

---

## Features

**Core Delivery**
- **Fast ingestion:** `POST /ingest/{routeKey}` persists the raw body and headers as `PENDING` and responds immediately with an `eventId`.
- **Async forwarding:** Delivers webhooks outside database transactions using a bounded `ThreadPoolTaskExecutor` and `OkHttpClient` with configurable timeouts.
- **Safe header & body handling:** Strips hop-by-hop headers, safely skips malformed headers, adds `X-HookPulse-Event-Id` / `X-HookPulse-Attempt`, and streams response bodies with a 16 KB cap.
- **Exponential backoff retries:** Automatically retries failed deliveries (`30s → 2m → 10m → 30m → 1h`) and moves exhausted events to `DEAD_LETTER`.
- **Multi-instance safe polling:** `RetryScheduler` claims due events atomically with PostgreSQL `FOR UPDATE SKIP LOCKED`, marks them `PENDING`, and dispatches post-commit so multiple replicas never double-send.
- **1-click replay:** Re-send any webhook immediately from the dashboard or via `POST /api/events/{id}/replay`.

**Security & Guardrails**
- **HMAC signature verification:** When a route defines a `signingSecret`, HookPulse verifies incoming signatures using constant-time HMAC-SHA256 for **Stripe** (`Stripe-Signature`), **Razorpay** (`X-Razorpay-Signature`), **GitHub** (`X-Hub-Signature-256`), **Wise** (`X-Wise-Signature`), and generic headers (`X-Signature-SHA256` / `X-HookPulse-Signature`). Invalid or missing signatures are saved as `DEAD_LETTER` (`sig fail`) and rejected with `401 Unauthorized` without forwarding.
- **SSRF protection:** Validates target URLs at route creation and again before every delivery (defending against DNS rebinding). Blocks loopback, RFC1918 private, link-local (`169.254.169.254`), CGNAT, IPv6 unique-local, and multicast addresses, and disables outbound HTTP redirects (`HOOKPULSE_ALLOW_PRIVATE_TARGETS=false` by default).
- **Optional API key auth:** Set `HOOKPULSE_API_KEY` to protect `/api/**` via `X-API-Key` or `Authorization: Bearer <key>` while keeping `/ingest/**` public for webhook providers.

**Developer Experience & Operations**
- **Light/dark dashboard UI:** Light theme by default with a persistent toggle, live 5s auto-refresh, inline KPI strip, status tabs, search, copyable ingest URLs, tabbed JSON inspector drawer, and keyboard shortcuts (`/`, `R`, `N`, `T`).
- **Dead-letter alerts:** Optionally set `HOOKPULSE_DEAD_LETTER_WEBHOOK_URL` to notify Slack, Discord, or any webhook receiver when an event moves to `DEAD_LETTER`.
- **OpenAPI / Swagger UI:** Interactive docs at `/swagger-ui.html` with built-in `X-API-Key` authorization.
- **Health endpoint & Docker:** Exposes `/actuator/health` for readiness probes, wired into a non-root multi-stage `Dockerfile`.
- **GitHub Actions CI:** Runs `./mvnw -B test` and verifies the Docker image build on every push and pull request.

---

## Architecture

```text
Webhook Provider (Stripe / Razorpay / GitHub / Wise)
          │
          ▼  POST /ingest/{routeKey}
   ┌──────────────┐     200 OK { eventId }  (401 if HMAC invalid)
   │  HookPulse   │────────────────────────► Provider
   └──────┬───────┘
          │ 1. Persist event (PostgreSQL)
          │ 2. After commit → dispatch async worker
          ▼
   ┌──────────────┐     HTTP POST (raw body + safe headers)
   │   Delivery   │────────────────────────────────────────► Target URL
   │   Service    │◄──────────────────────────────────────── 2xx / 5xx / timeout
   └──────┬───────┘
          │ Log DeliveryAttempt (status, latency, body/error)
          │ On failure → RETRYING (next_retry_at) or DEAD_LETTER (+ optional alert)
          ▼
   ┌──────────────┐
   │RetryScheduler│  Claims due RETRYING events (FOR UPDATE SKIP LOCKED)
   └──────────────┘
```

---

## Project Layout

```text
hookpulse-proxy/
├── .github/workflows/ci.yml      # GitHub Actions: tests + Docker build
├── docs/dashboard.png            # Dashboard preview screenshot
├── docker-compose.yml            # PostgreSQL 16 service
├── .env.example                  # Environment variable template
├── LICENSE                       # MIT License
├── SECURITY.md                   # Disclosure policy & hardening notes
├── CONTRIBUTING.md               # Contributor & dev workflow guide
├── frontend/
│   └── index.html                # Single-page light/dark dashboard
└── backend/
    ├── Dockerfile                # Multi-stage Java 21 image with healthcheck
    ├── pom.xml                   # Maven config (Java 21, Spring Boot 3.4.5)
    ├── mvnw / mvnw.cmd           # Maven Wrapper
    └── src/
        ├── main/java/com/hookpulse/
        │   ├── config/           # OkHttp, Async, CORS, OpenAPI, ApiKeyAuthFilter
        │   ├── controller/       # Ingest, Route, and Event REST controllers
        │   ├── dto/              # Java record request/response DTOs
        │   ├── entity/           # WebhookRoute, WebhookEvent, DeliveryAttempt
        │   ├── exception/        # Global exception handler
        │   ├── repository/       # Spring Data JPA repositories
        │   ├── scheduler/        # RetryScheduler
        │   └── service/          # Ingest, Delivery, Route, Event, Signature, SSRF, Alerts
        ├── main/resources/
        │   ├── application.yml
        │   ├── db/migration/
        │   │   ├── V1__init_schema.sql
        │   │   └── V2__add_signature_fields.sql
        │   └── static/index.html # Dashboard served at http://localhost:9081/
        └── test/java/com/hookpulse/
            ├── config/           # ApiKeyAuthFilterTest
            ├── scheduler/        # RetrySchedulerTest
            └── service/          # Delivery, Route, Signature, SSRF, DeadLetterAlert tests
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

Flyway runs database migrations (`V1`–`V2`) automatically on startup.

- **Dashboard:** http://localhost:9081
- **Swagger UI:** http://localhost:9081/swagger-ui.html
- **OpenAPI JSON:** http://localhost:9081/v3/api-docs
- **Health check:** http://localhost:9081/actuator/health

### Run with Docker

```bash
docker build -t hookpulse-backend ./backend
docker run --rm -p 9081:9081 \
  -e DB_HOST=host.docker.internal \
  -e DB_USER=hookpulse \
  -e DB_PASSWORD=hookpulse \
  hookpulse-backend
```

---

## Configuration

All settings can be overridden via environment variables (see [`.env.example`](.env.example)):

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
| `HOOKPULSE_RETRY_BATCH_SIZE` | `50` | Max due events claimed per poll |
| `HOOKPULSE_ALLOW_PRIVATE_TARGETS` | `false` | Set `true` only for local dev to allow forwarding to `localhost`/private IPs |
| `HOOKPULSE_API_KEY` | *(blank)* | Optional API key to protect `/api/**` (`X-API-Key` or `Bearer` token) |
| `HOOKPULSE_DEAD_LETTER_WEBHOOK_URL` | *(blank)* | Optional Slack/Discord/webhook URL notified on `DEAD_LETTER` |

---

## API Overview

| Method | Endpoint | Description |
|--------|----------|-------------|
| `POST` | `/ingest/{routeKey}` | Public webhook receiver. Verifies HMAC if configured, saves event, dispatches async delivery. |
| `GET` | `/api/routes` | List configured routes. |
| `POST` | `/api/routes` | Create a route (auto-generates `routeKey` if omitted). |
| `DELETE` | `/api/routes/{id}` | Delete a route and its events. |
| `GET` | `/api/events?routeId=&status=&page=0&size=25` | Paginated events list, newest first. |
| `GET` | `/api/events/stats` | Total, delivery rate, retrying, pending, and dead-letter counts. |
| `GET` | `/api/events/{id}` | Full event detail with payload, headers, and attempt history. |
| `POST` | `/api/events/{id}/replay` | Immediately re-attempt delivery and record a new attempt. |
| `GET` | `/actuator/health` | Service health probe (`show-details: never`). |

### Retry Schedule

When a target returns a non-`2xx` status, times out, or fails to connect:

1. Failure 1 → retry in **30s**
2. Failure 2 → retry in **2m**
3. Failure 3 → retry in **10m**
4. Failure 4 → retry in **30m**
5. Failure 5+ → retry in **1h**

Once `attempt_count >= max_retries`, the event status moves to `DEAD_LETTER` (and triggers `HOOKPULSE_DEAD_LETTER_WEBHOOK_URL` if configured).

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

---

## Running Tests

```bash
cd backend
./mvnw test
```

Runs **35 unit tests** covering API key auth, HMAC signature verification (Stripe, Razorpay, GitHub, Wise, generic), SSRF validation, retry claiming (`SKIP LOCKED`), backoff calculation, route creation, and dead-letter alerts.

---

## Security & Production Notes

Before exposing an instance publicly, review [SECURITY.md](SECURITY.md). Set a strong `HOOKPULSE_API_KEY`, keep `HOOKPULSE_ALLOW_PRIVATE_TARGETS=false`, restrict CORS origins for your domain, and terminate HTTPS (plus rate limiting) at your reverse proxy.

## Roadmap

- Persistent event retention cleanup job (`HOOKPULSE_RETENTION_DAYS`)
- Outbound rate limiting per route
- Testcontainers integration tests against PostgreSQL
- OIDC / SSO option for multi-user teams

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md).

## License

Released under the [MIT License](LICENSE). Copyright (c) 2026 Abhishek Sharma.
