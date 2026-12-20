-- One database and one owner per service: no service can read another service's tables.
-- Local development credentials only.
CREATE USER booking WITH PASSWORD 'booking';
CREATE DATABASE booking OWNER booking;
REVOKE CONNECT ON DATABASE booking FROM PUBLIC;

CREATE USER payments WITH PASSWORD 'payments';
CREATE DATABASE payments OWNER payments;
REVOKE CONNECT ON DATABASE payments FROM PUBLIC;

CREATE USER notifications WITH PASSWORD 'notifications';
CREATE DATABASE notifications OWNER notifications;
REVOKE CONNECT ON DATABASE notifications FROM PUBLIC;
