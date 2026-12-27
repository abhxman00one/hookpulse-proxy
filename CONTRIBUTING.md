# Contributing to HookPulse

Thanks for taking an interest in improving HookPulse. Contributions, bug reports, and ideas are welcome.

## Local Setup

### Prerequisites
- Java 21+
- PostgreSQL 14+ (or Docker Desktop for `docker compose up -d`)
- Maven (or use the included `./mvnw` wrapper inside `backend/`)

### Running Locally

```bash
cp .env.example .env
docker compose up -d
cd backend && ./mvnw spring-boot:run
```

The dashboard runs at `http://localhost:9081` and Swagger UI at `http://localhost:9081/swagger-ui.html`.

## Running Tests

```bash
cd backend && ./mvnw test
```

## Making Changes

1. Fork the repository and create a branch from `main` (e.g. `feat/hmac-verification` or `fix/retry-backoff`).
2. Keep changes focused and small. Match the existing Java 21 / Spring Boot style:
   - Use Java `record`s for DTOs.
   - Keep outbound HTTP calls outside database transactions.
   - Escape all dynamic values rendered in `frontend/index.html`.
   - If you update `frontend/index.html`, copy it to `backend/src/main/resources/static/index.html`.
3. Add or update unit tests for new behavior.
4. Ensure `./mvnw test` passes before opening a pull request.
5. Never commit `.env` files, secrets, or local database dumps.

## Database Migrations

Schema changes go in `backend/src/main/resources/db/migration/` as new Flyway versioned scripts (`V2__...sql`, `V3__...sql`). Never modify an already-applied migration.

## Reporting Bugs & Suggesting Features

Open an issue with steps to reproduce, expected vs. actual behavior, and your Java/PostgreSQL versions. For security issues, see [SECURITY.md](SECURITY.md).
