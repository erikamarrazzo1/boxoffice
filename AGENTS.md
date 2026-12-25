# AGENTS.md

Instructions for AI coding agents. Read `README.md` first for the architecture, the use cases and the reasons behind the design.

## Commands

```bash
./mvnw verify                                  # full build and tests, needs Docker running
./mvnw verify -pl booking-service -am          # one module and what it depends on
./mvnw test -pl booking-service -am -Dtest=BookingFlowTests -Dsurefire.failIfNoSpecifiedTests=false
docker compose up -d --build --wait            # run everything locally
```

## Domain

### Vocabulary

- **Account**: someone who can log in, with role `ADMIN` or `CUSTOMER`. Stored in `booking-service`.
- **Screening**: a movie shown in a room at a given time, with one price for all seats.
- **Seat**: a place in one screening, not in the room. The same chair at two screenings is two seats.
- **Hold**: a temporary claim on a seat while the customer pays. Lives in Redis and expires by itself.
- **Booking**: a customer's request for one seat. *Active* means `PENDING` or `CONFIRMED`, *closed* means `CANCELLED` or `EXPIRED`.
- **Customer**: the account that made a booking. A booking stores its id and email.
- **Payment**: the attempt to charge one booking. There is exactly one per booking.
- **Reconciliation**: asking the provider for an outcome that no webhook has brought.
- **Late payment**: a payment that succeeds when its booking is already closed.

### Booking states

| From | To | When |
|---|---|---|
| `PENDING` | `CONFIRMED` | the payment succeeded |
| `PENDING` | `CANCELLED` | the payment failed |
| `PENDING` | `EXPIRED` | the hold expired without an outcome |

`CONFIRMED`, `CANCELLED` and `EXPIRED` are final.

### Payment states

| From | To | When |
|---|---|---|
| `PENDING` | `REQUESTED` | the provider accepted the request |
| `PENDING`, `REQUESTED` | `FAILED` | the provider reports a failure, or does not know the payment |
| `PENDING`, `REQUESTED`, `FAILED` | `SUCCEEDED` | the provider reports a success |
| `SUCCEEDED` | `REFUND_PENDING` | the booking was already closed |
| `REFUND_PENDING` | `REFUNDED` | the provider accepted the refund |

`FAILED` to `SUCCEEDED` is intentional: if the provider took the money, we must know it in order to give it back.

### Events

| Event | Published by | Reaction |
|---|---|---|
| `BookingCreated` | booking | payments requests the payment |
| `PaymentRequested` | payments | none, informational |
| `PaymentSucceeded` | payments | booking confirms, or asks for a refund if it is closed |
| `PaymentFailed` | payments | booking cancels and frees the seat |
| `BookingConfirmed`, `BookingCancelled`, `BookingExpired` | booking | notifications tells the customer |
| `RefundRequested` | booking | payments refunds, notifications tells the customer |

### Rules that are easy to miss

- The booking keeps the price of the moment it was created.
- A screening that has started cannot be booked.
- `booking-service` alone decides who has a seat. `payments-service` only reports what happened to the money.
- The seat is freed when the hold expires, even if the provider is unreachable. Reconciliation goes on afterwards.
- A booking that is still `PENDING` just after its hold expired can be confirmed: the seat is still its own.

### Access

| Action | Who |
|---|---|
| browse screenings and seats | anyone |
| register, log in | anyone |
| schedule a screening | `ADMIN` |
| book a seat | `CUSTOMER`, with the email of their account |
| see a booking | its customer, or `ADMIN`. Others get `404`, so that ids are not confirmed. |
| see the notifications of a booking | their recipient, or `ADMIN`. Others get an empty list. |

Every endpoint not listed in `SecurityConfiguration` is denied. Add new endpoints there explicitly.

### Out of scope

Cancellation by the customer, refunds of confirmed bookings, several seats in one booking, different prices per seat.

## Invariants

A change that breaks one of these is wrong, even if the tests pass:

1. A seat never has two active bookings. The unique index `uq_bookings_active_seat` guarantees it, the Redis hold is only an optimization.
2. A closed booking (`CANCELLED`, `EXPIRED`) is never reactivated. A payment that arrives late is refunded.
3. Events are published only through `EventPublisher`, in the same transaction as the state change. Never send to Kafka directly from a use case.
4. Every Kafka listener and webhook can receive the same message many times, late or out of order.
5. No remote call to the payment provider inside a database transaction.
6. Passwords are stored only as BCrypt hashes, and neither passwords nor hashes appear in responses, logs or events.
7. A webhook is processed only if its `Boxoffice-Signature` matches the raw body. Verify before parsing, and never re-serialize the body before checking it.

## Structure

Each service except `fake-payment-provider` has the same packages:

- `domain`: plain Java. No Spring, JPA, Kafka or Jackson imports.
- `application`: use cases, and the interfaces they need.
- `adapter/in`, `adapter/out`: web, Kafka, scheduling, persistence, Redis, HTTP.
- `config`: Spring configuration.

Services share only `shared-events`. They never read each other's database or depend on each other's code.

## Common tasks

**Change the database:** add a new `V<n>__description.sql` in `src/main/resources/db/migration`. Never edit an existing migration, Flyway rejects it.

**Add an event:** create a record in `shared-events` that implements `IntegrationEvent`, publish it through `EventPublisher`, and handle its simple class name in the `switch` of each interested listener. Add fields to existing events, do not rename or remove them.

**Add a setting:** put the default in `application.properties` or in the `@ConfigurationProperties` record. If it is useful when running the demo, expose it in `docker-compose.yml` and document it in `README.md`.

## Conventions

- Tests come with the change. Use Testcontainers for infrastructure, do not mock the database or Kafka. Wait with Awaitility, never with `Thread.sleep`.
- No comments or Javadoc, unless they explain something the code cannot show.
- Constructor injection. No Lombok.
- Keep classes package-private unless another package needs them.
- Conventional Commits, in English: `feat:`, `fix:`, `docs:`, `refactor:`, `test:`, `build:`.

## Ask first

- Adding a module, a dependency or an infrastructure component.
- Changing an event contract or an invariant above.
