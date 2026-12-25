CREATE TABLE accounts (
    id            uuid PRIMARY KEY,
    email         varchar(254) NOT NULL UNIQUE,
    password_hash varchar(100) NOT NULL,
    role          varchar(20)  NOT NULL CHECK (role IN ('ADMIN', 'CUSTOMER')),
    created_at    timestamptz  NOT NULL
);

ALTER TABLE bookings ADD COLUMN customer_id uuid REFERENCES accounts (id);
