package io.github.erikamarrazzo1.boxoffice.payments.adapter.out.persistence;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import io.github.erikamarrazzo1.boxoffice.payments.domain.Payment;
import io.github.erikamarrazzo1.boxoffice.payments.domain.PaymentStatus;

@Entity
@Table(name = "payments")
class PaymentEntity {

    @Id
    private UUID id;
    private UUID bookingId;
    private BigDecimal amount;
    private String currency;
    @Enumerated(EnumType.STRING)
    private PaymentStatus status;
    private Instant createdAt;
    private Instant nextCheckAt;

    protected PaymentEntity() {
    }

    PaymentEntity(Payment payment) {
        this.id = payment.id();
        this.bookingId = payment.bookingId();
        this.amount = payment.amount();
        this.currency = payment.currency();
        this.status = payment.status();
        this.createdAt = payment.createdAt();
        this.nextCheckAt = payment.nextCheckAt();
    }

    void updateFrom(Payment payment) {
        this.status = payment.status();
        this.nextCheckAt = payment.nextCheckAt();
    }

    Payment toDomain() {
        return new Payment(id, bookingId, amount, currency, createdAt, status, nextCheckAt);
    }

}
