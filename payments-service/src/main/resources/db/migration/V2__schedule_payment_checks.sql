ALTER TABLE payments ADD COLUMN next_check_at timestamptz;

UPDATE payments SET next_check_at = now() WHERE status IN ('PENDING', 'REQUESTED');

CREATE INDEX ix_payments_next_check ON payments (next_check_at) WHERE next_check_at IS NOT NULL;
