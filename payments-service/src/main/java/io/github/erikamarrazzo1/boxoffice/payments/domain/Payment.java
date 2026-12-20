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
    private Instant nextCheckAt;

    public Payment(UUID id, UUID bookingId, BigDecimal amount, String currency, Instant createdAt, PaymentStatus status,
            Instant nextCheckAt) {
        this.id = id;
        this.bookingId = bookingId;
        this.amount = amount;
        this.currency = currency;
        this.createdAt = createdAt;
        this.status = status;
        this.nextCheckAt = nextCheckAt;
    }

    public static Payment create(UUID bookingId, BigDecimal amount, String currency, Instant now, Instant firstCheckAt) {
        return new Payment(UUID.randomUUID(), bookingId, amount, currency, now, PaymentStatus.PENDING, firstCheckAt);
    }

    public boolean markRequested() {
        // The webhook can arrive before the response to our request.
        if (status != PaymentStatus.PENDING) {
            return false;
        }
        status = PaymentStatus.REQUESTED;
        return true;
    }

    public boolean succeed() {
        if (status == PaymentStatus.SUCCEEDED) {
            return false;
        }
        status = PaymentStatus.SUCCEEDED;
        nextCheckAt = null;
        return true;
    }

    public boolean fail() {
        if (status == PaymentStatus.SUCCEEDED || status == PaymentStatus.FAILED) {
            return false;
        }
        status = PaymentStatus.FAILED;
        nextCheckAt = null;
        return true;
    }

    public boolean checkAgainAt(Instant instant) {
        if (nextCheckAt == null) {
            return false;
        }
        nextCheckAt = instant;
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

    public Instant nextCheckAt() {
        return nextCheckAt;
    }

}
