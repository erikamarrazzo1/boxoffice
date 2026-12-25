package io.github.erikamarrazzo1.boxoffice.booking.adapter.out.persistence;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Currency;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import io.github.erikamarrazzo1.boxoffice.booking.domain.Booking;
import io.github.erikamarrazzo1.boxoffice.booking.domain.BookingStatus;
import io.github.erikamarrazzo1.boxoffice.booking.domain.Money;

@Entity
@Table(name = "bookings")
class BookingEntity {

    @Id
    private UUID id;
    private UUID seatId;
    private UUID customerId;
    private String customerEmail;
    private BigDecimal price;
    private String currency;
    @Enumerated(EnumType.STRING)
    private BookingStatus status;
    private Instant createdAt;
    private Instant holdExpiresAt;

    protected BookingEntity() {
    }

    BookingEntity(Booking booking) {
        this.id = booking.id();
        this.seatId = booking.seatId();
        this.customerId = booking.customerId();
        this.customerEmail = booking.customerEmail();
        this.price = booking.price().amount();
        this.currency = booking.price().currency().getCurrencyCode();
        this.status = booking.status();
        this.createdAt = booking.createdAt();
        this.holdExpiresAt = booking.holdExpiresAt();
    }

    void updateFrom(Booking booking) {
        this.status = booking.status();
    }

    Booking toDomain() {
        return new Booking(id, seatId, customerId, customerEmail, new Money(price, Currency.getInstance(currency)),
                createdAt, holdExpiresAt, status);
    }

}
