CREATE TABLE webhook_routes (
    id              UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    name            VARCHAR(120) NOT NULL,
    route_key       VARCHAR(100) NOT NULL,
    target_url      TEXT         NOT NULL,
    signing_secret  TEXT,
    max_retries     INTEGER      NOT NULL DEFAULT 5,
    is_active       BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_webhook_routes_route_key UNIQUE (route_key),
    CONSTRAINT chk_webhook_routes_max_retries CHECK (max_retries >= 0)
);

CREATE INDEX idx_webhook_routes_route_key ON webhook_routes (route_key);

CREATE TABLE webhook_events (
    id              UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    route_id        UUID         NOT NULL REFERENCES webhook_routes (id) ON DELETE CASCADE,
    headers         JSONB        NOT NULL DEFAULT '{}'::jsonb,
    raw_payload     TEXT         NOT NULL,
    status          VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    attempt_count   INTEGER      NOT NULL DEFAULT 0,
    next_retry_at   TIMESTAMPTZ,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_webhook_events_status CHECK (status IN ('PENDING', 'DELIVERED', 'RETRYING', 'DEAD_LETTER')),
    CONSTRAINT chk_webhook_events_attempt_count CHECK (attempt_count >= 0)
);

CREATE INDEX idx_webhook_events_status_next_retry ON webhook_events (status, next_retry_at);
CREATE INDEX idx_webhook_events_route_id ON webhook_events (route_id);

CREATE TABLE delivery_attempts (
    id              UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    event_id        UUID         NOT NULL REFERENCES webhook_events (id) ON DELETE CASCADE,
    http_status     INTEGER,
    response_body   TEXT,
    latency_ms      BIGINT       NOT NULL,
    error_message   TEXT,
    attempted_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_delivery_attempts_latency_ms CHECK (latency_ms >= 0)
);

CREATE INDEX idx_delivery_attempts_event_id ON delivery_attempts (event_id);
