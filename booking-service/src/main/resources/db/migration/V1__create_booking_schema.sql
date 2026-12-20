CREATE TABLE screenings (
    id         uuid PRIMARY KEY,
    movie      varchar(200)   NOT NULL,
    room       varchar(50)    NOT NULL,
    starts_at  timestamptz    NOT NULL,
    price      numeric(10, 2) NOT NULL CHECK (price > 0),
    currency   varchar(3)     NOT NULL
);

CREATE TABLE seats (
    id           uuid PRIMARY KEY,
    screening_id uuid    NOT NULL REFERENCES screenings (id),
    seat_row     integer NOT NULL,
    seat_number  integer NOT NULL,
    CONSTRAINT uq_seats_position UNIQUE (screening_id, seat_row, seat_number)
);

CREATE TABLE bookings (
    id              uuid PRIMARY KEY,
    seat_id         uuid           NOT NULL REFERENCES seats (id),
    customer_email  varchar(254)   NOT NULL,
    price           numeric(10, 2) NOT NULL,
    currency        varchar(3)     NOT NULL,
    status          varchar(20)    NOT NULL CHECK (status IN ('PENDING', 'CONFIRMED', 'CANCELLED', 'EXPIRED')),
    created_at      timestamptz    NOT NULL,
    hold_expires_at timestamptz    NOT NULL
);

-- The guarantee against double booking: at most one active booking per seat.
-- Cancelled and expired bookings are kept as history and do not block the seat.
CREATE UNIQUE INDEX uq_bookings_active_seat ON bookings (seat_id) WHERE status IN ('PENDING', 'CONFIRMED');

-- Transactional outbox: events are written with the state change and relayed to Kafka afterwards.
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
