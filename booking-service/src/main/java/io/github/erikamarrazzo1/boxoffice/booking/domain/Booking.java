package io.github.erikamarrazzo1.boxoffice.booking.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

public final class Booking {

    private final UUID id;
    private final UUID seatId;
    private final String customerEmail;
    private final Money price;
    private final Instant createdAt;
    private final Instant holdExpiresAt;
    private BookingStatus status;

    public Booking(UUID id, UUID seatId, String customerEmail, Money price, Instant createdAt,
            Instant holdExpiresAt, BookingStatus status) {
        this.id = id;
        this.seatId = seatId;
        this.customerEmail = customerEmail;
        this.price = price;
        this.createdAt = createdAt;
        this.holdExpiresAt = holdExpiresAt;
        this.status = status;
    }

    public static Booking create(Screening screening, Seat seat, String customerEmail, Instant now,
            Duration holdDuration) {
        if (!seat.screeningId().equals(screening.id())) {
            throw new IllegalArgumentException("Seat does not belong to the screening");
        }
        if (screening.hasStartedAt(now)) {
            throw new ScreeningAlreadyStartedException(screening.id());
        }
        return new Booking(UUID.randomUUID(), seat.id(), customerEmail, screening.price(), now,
                now.plus(holdDuration), BookingStatus.PENDING);
    }

    public boolean confirm() {
        return leavePendingFor(BookingStatus.CONFIRMED);
    }

    public boolean cancel() {
        return leavePendingFor(BookingStatus.CANCELLED);
    }

    public boolean expire() {
        return leavePendingFor(BookingStatus.EXPIRED);
    }

    public boolean isClosed() {
        return status == BookingStatus.CANCELLED || status == BookingStatus.EXPIRED;
    }

    private boolean leavePendingFor(BookingStatus newStatus) {
        if (status != BookingStatus.PENDING) {
            return false;
        }
        status = newStatus;
        return true;
    }

    public UUID id() {
        return id;
    }

    public UUID seatId() {
        return seatId;
    }

    public String customerEmail() {
        return customerEmail;
    }

    public Money price() {
        return price;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant holdExpiresAt() {
        return holdExpiresAt;
    }

    public BookingStatus status() {
        return status;
    }

}
