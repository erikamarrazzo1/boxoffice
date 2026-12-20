CREATE TABLE notifications (
    event_id   uuid PRIMARY KEY,
    booking_id uuid         NOT NULL,
    recipient  varchar(254) NOT NULL,
    subject    varchar(300) NOT NULL,
    body       text         NOT NULL,
    sent_at    timestamptz  NOT NULL
);

CREATE INDEX ix_notifications_booking ON notifications (booking_id);
