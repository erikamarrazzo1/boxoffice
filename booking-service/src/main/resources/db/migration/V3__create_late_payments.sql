CREATE TABLE late_payments (
    payment_id     uuid PRIMARY KEY,
    booking_id     uuid        NOT NULL REFERENCES bookings (id),
    booking_status varchar(20) NOT NULL,
    recorded_at    timestamptz NOT NULL
);
