CREATE INDEX ix_bookings_pending_expiry ON bookings (hold_expires_at) WHERE status = 'PENDING';
