CREATE TABLE payments (
    id         uuid PRIMARY KEY,
    booking_id uuid           NOT NULL UNIQUE,
    amount     numeric(10, 2) NOT NULL,
    currency   varchar(3)     NOT NULL,
    status     varchar(20)    NOT NULL,
    created_at timestamptz    NOT NULL
);

CREATE TABLE processed_webhooks (
    event_id     uuid PRIMARY KEY,
    processed_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE outbox_events (
    position     bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    event_id     uuid         NOT NULL UNIQUE,
    event_type   varchar(100) NOT NULL,
    topic        varchar(100) NOT NULL,
    message_key  varchar(100) NOT NULL,
    payload      text         NOT NULL,
    created_at   timestamptz  NOT NULL,
    published_at timestamptz
);

CREATE INDEX ix_outbox_events_unpublished ON outbox_events (position) WHERE published_at IS NULL;
