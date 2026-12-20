package io.github.erikamarrazzo1.boxoffice.payments.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public final class Payment {

    private final UUID id;
    private final UUID bookingId;
    private final BigDecimal amount;
    private final String currency;
    private final Instant createdAt;
    private PaymentStatus status;

    /** Rebuilds a stored payment. Use {@link #create} for a new one. */
    public Payment(UUID id, UUID bookingId, BigDecimal amount, String currency, Instant createdAt, PaymentStatus status) {
        this.id = id;
        this.bookingId = bookingId;
        this.amount = amount;
        this.currency = currency;
        this.createdAt = createdAt;
        this.status = status;
    }

    public static Payment create(UUID bookingId, BigDecimal amount, String currency, Instant now) {
        return new Payment(UUID.randomUUID(), bookingId, amount, currency, now, PaymentStatus.PENDING);
    }

    /**
     * Records that the provider accepted the request.
     *
     * @return {@code false} if nothing changed: the webhook can be faster than the response to our request,
     * and the outcome it brought must not be overwritten
     */
    public boolean markRequested() {
        if (status != PaymentStatus.PENDING) {
            return false;
        }
        status = PaymentStatus.REQUESTED;
        return true;
    }

    /** @return {@code false} if the payment had already succeeded */
    public boolean succeed() {
        if (status == PaymentStatus.SUCCEEDED) {
            return false;
        }
        status = PaymentStatus.SUCCEEDED;
        return true;
    }

    public UUID id() {
        return id;
    }

    public UUID bookingId() {
        return bookingId;
    }

    public BigDecimal amount() {
        return amount;
    }

    public String currency() {
        return currency;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public PaymentStatus status() {
        return status;
    }

}
