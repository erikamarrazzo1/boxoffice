# boxoffice

Event-driven cinema seat reservation with simulated payments.

## Technologies

☕ **Java** 17 \
🍃 **Spring Boot** 4.1.4 \
🪶 **Maven** 3.9.11 \
📨 **Kafka** 4.1.0 (KRaft) \
🐘 **PostgreSQL** 17 \
🟥 **Redis** 8 \
🛫 **Flyway** \
🧪 **Testcontainers** \
📖 **Swagger UI** (springdoc) \
🐳 **Docker Compose**

## Why it exists

Booking a seat looks simple until two people want the same one, the payment provider goes silent, or the confirmation arrives twice, or after the seat has gone to someone else. This project is a small system that handles those cases correctly:

- a seat is never sold twice;
- a seat is never locked forever by a payment that does not arrive;
- money is never kept for a booking that does not have a seat.

Everything runs locally. The payment provider is a fake one that can be told to misbehave.

## Architecture

```mermaid
flowchart LR
    customer([Customer]) -->|REST| booking[booking-service]
    booking --- bookingdb[(PostgreSQL<br/>booking)]
    booking --- redis[(Redis<br/>seat holds)]
    booking -->|booking-events| kafka{{Kafka}}
    kafka -->|payment-events| booking
    kafka -->|booking-events| payments[payments-service]
    payments -->|payment-events| kafka
    payments --- paymentsdb[(PostgreSQL<br/>payments)]
    payments -->|HTTP requests| provider[fake-payment-provider]
    provider -->|HTTP webhooks| payments
    kafka -->|booking-events| notifications[notifications-service]
    notifications --- notificationsdb[(PostgreSQL<br/>notifications)]
```

| Module | Port | Responsibility |
|---|---|---|
| `booking-service` | 8080 | Screenings, seats and bookings. Decides who gets a seat. |
| `payments-service` | 8081 | Requests payments and refunds, receives webhooks, reconciles missing outcomes. |
| `notifications-service` | 8082 | Stores one message per event for the customer. Sending is simulated. |
| `fake-payment-provider` | 8083 | Simulates an external provider, with configurable failures. |
| `shared-events` | – | Event contracts. Plain Java, no Spring. |

Kafka carries internal events only. The provider is an external system, so it talks plain HTTP.

## Quick start

You only need Docker.

```bash
git clone https://github.com/erikamarrazzo1/boxoffice.git
cd boxoffice
docker compose up -d --build --wait
```

You can try the APIs from the browser with Swagger UI:

- bookings and screenings: http://localhost:8080/swagger-ui/index.html
- notifications: http://localhost:8082/swagger-ui/index.html

Or from the terminal:

**1. Create a screening** and copy its `id` from the response:

```bash
curl localhost:8080/api/screenings -H 'Content-Type: application/json' \
  -d '{"movie": "Metropolis", "room": "Room 1", "startsAt": "2035-01-01T20:30:00Z", "price": 9.50, "currency": "EUR", "rows": 2, "seatsPerRow": 3}'
```

**2. List its seats** and copy the `id` of one of them:

```bash
curl localhost:8080/api/screenings/<screening-id>/seats
```

**3. Book the seat** and copy the booking `id`:

```bash
curl localhost:8080/api/bookings -H 'Content-Type: application/json' \
  -d '{"seatId": "<seat-id>", "customerEmail": "ada@example.com"}'
```

**4. Check the booking and its notification.** After a few seconds the status goes from `PENDING` to `CONFIRMED`:

```bash
curl localhost:8080/api/bookings/<booking-id>
curl "localhost:8082/api/notifications?bookingId=<booking-id>"
```

Booking the same seat again returns `409 Conflict`.

To stop everything: `docker compose down` (add `-v` to delete the data too).

### Make the provider misbehave

```bash
HOLD_DURATION=20s RECONCILIATION_LEAD=5s FAILURE_RATE=0.2 LOST_WEBHOOK_RATE=0.2 \
DUPLICATE_WEBHOOK_RATE=0.4 OUT_OF_ORDER_WEBHOOK_RATE=0.4 \
SLOW_PAYMENT_RATE=0.3 SLOW_PAYMENT_DELAY=35s docker compose up -d --wait
```

| Variable | Default | Effect |
|---|---|---|
| `HOLD_DURATION` | `10m` | How long an unpaid seat is held |
| `RECONCILIATION_LEAD` | `30s` | How long before the hold expires the provider is asked for a missing outcome |
| `FAILURE_RATE` | `0` | Share of payments that fail |
| `LOST_WEBHOOK_RATE` | `0` | Share of payments whose webhooks are never sent |
| `DUPLICATE_WEBHOOK_RATE` | `0` | Share of webhooks delivered five times |
| `OUT_OF_ORDER_WEBHOOK_RATE` | `0` | Share of payments whose outcome is sent before `payment.processing` |
| `SLOW_PAYMENT_RATE` | `0` | Share of payments settled only after `SLOW_PAYMENT_DELAY` |
| `SLOW_PAYMENT_DELAY` | `15m` | Time a slow payment takes |

Run `docker compose up -d` without variables to go back to the defaults.

## Use cases

```mermaid
stateDiagram-v2
    [*] --> PENDING: seat held
    PENDING --> CONFIRMED: payment succeeded
    PENDING --> CANCELLED: payment failed
    PENDING --> EXPIRED: no outcome in time
```

### UC1. Successful booking

1. The customer picks a seat. The booking is stored as `PENDING` and the seat is held for 10 minutes.
2. `payments-service` requests the payment. The provider accepts it and later sends `payment.succeeded`.
3. The booking becomes `CONFIRMED` and the customer receives one notification.

Of any number of concurrent requests for the same seat, only one succeeds.

### UC2. Payment failed or never arrived

- **Failed:** the booking becomes `CANCELLED` and the seat is free immediately.
- **Webhook lost:** shortly before the hold expires, `payments-service` asks the provider for the status. If the payment succeeded, the booking is confirmed.
- **No outcome:** when the hold expires, the booking becomes `EXPIRED` and the seat is free, even if the provider is down.

Payment requests are retried with exponential backoff and a limited number of attempts.

### UC3. Duplicate, late or out-of-order webhooks

- **Duplicate:** processed event ids are stored, so the same webhook received five times causes one state change and one notification.
- **Out of order:** a `payment.processing` received after the outcome changes nothing.
- **Late:** a success for a closed booking never reactivates it, since the seat may belong to someone else. The case is recorded in `late_payments`, the payment is refunded and the customer is told.

## Testing

```bash
./mvnw verify
```

This needs JDK 17 or later and a running Docker. Integration tests use Testcontainers with real PostgreSQL, Kafka and Redis, and a real HTTP server in place of the provider. They include:

- 20 simultaneous requests for one seat, with exactly one booking created;
- losing the Redis hold, with the database still preventing a double booking;
- the same webhook, payment event and confirmation event delivered five times;
- a webhook that arrives before the response to the payment request;
- a success that arrives after expiry, when the seat already has a new owner;
- a refund that is retried until the provider accepts it.

## Design decisions and trade-offs

**Redis for speed, PostgreSQL for correctness.** The Redis hold turns away most competing requests without touching the bookings table. The guarantee is a partial unique index allowing one `PENDING` or `CONFIRMED` booking per seat. If Redis loses its data, no seat is sold twice. If Redis is down, new bookings fail: consistency was preferred over availability.

**Transactional outbox.** Events are stored in the same transaction as the state change and sent to Kafka by a relay, so neither can happen without the other. The relay polls every 500 ms, which adds some latency but needs no extra infrastructure. Delivery is at least once.

**Idempotent consumers.** Duplicates are expected everywhere. They are absorbed by state transitions that happen once, by unique keys on event ids, and by idempotency keys sent to the provider.

**The seat is released on time, whatever the provider does.** Reconciliation starts before the hold expires and continues afterwards if the outcome is still unknown. Expiry never waits for it. The price is an occasional refund, which is better than a seat blocked by someone else's outage.

**Refunds are a state, not a message.** A refund stays `REFUND_PENDING` in the database and is retried every 30 seconds until the provider accepts it, so it survives restarts and long outages.

**Choreography instead of an orchestrator.** Each service reacts to events. With three services and one flow this is easy to follow. With more steps, an explicit orchestrator would be clearer.

**One database per service, on one PostgreSQL server.** Each service has its own user and cannot read the others' tables. A single container keeps the local setup light.

**Some duplicated code.** `booking-service` and `payments-service` each have their own copy of the outbox. A shared library would couple their releases for about a hundred lines.

**Domain without frameworks.** Domain classes are plain Java. JPA, Kafka, Redis and HTTP live in adapters behind interfaces, except in the fake provider, which is too small to benefit.

## What I would do in production

- **Security:** authenticate customers, restrict who can schedule screenings, verify webhook signatures, and keep credentials in a secret manager.
- **Dead-letter topics:** messages that keep failing are already set aside. They would need alerts and a way to replay them.
- **Observability:** distributed tracing across HTTP and Kafka, and metrics on outbox lag, expired bookings, pending refunds and late payments.
- **Outbox:** delete published rows periodically, and consider change data capture with Debezium if the polling latency matters.
- **Event contracts:** a schema registry with compatibility checks, instead of a shared Java module.
- **Kafka and databases:** replication, backups, and separate database servers where the load justifies it.
- **Refunds:** a limit on attempts, followed by manual review.
- **Notifications:** a real email provider, with the event id as idempotency key.
- **API:** pagination of screenings, rate limiting, and an idempotency key on booking creation.
