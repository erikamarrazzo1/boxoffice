package io.github.erikamarrazzo1.boxoffice.booking.application;

import java.time.Clock;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.erikamarrazzo1.boxoffice.booking.domain.Booking;
import io.github.erikamarrazzo1.boxoffice.booking.domain.Customer;
import io.github.erikamarrazzo1.boxoffice.booking.domain.Screening;
import io.github.erikamarrazzo1.boxoffice.booking.domain.Seat;
import io.github.erikamarrazzo1.boxoffice.booking.domain.SeatUnavailableException;
import io.github.erikamarrazzo1.boxoffice.events.BookingCancelled;
import io.github.erikamarrazzo1.boxoffice.events.BookingConfirmed;
import io.github.erikamarrazzo1.boxoffice.events.BookingCreated;
import io.github.erikamarrazzo1.boxoffice.events.BookingExpired;
import io.github.erikamarrazzo1.boxoffice.events.IntegrationEvent;
import io.github.erikamarrazzo1.boxoffice.events.RefundRequested;

@Service
public class BookingService {

    private static final int EXPIRY_BATCH_SIZE = 100;

    private final BookingRepository bookings;
    private final ScreeningRepository screenings;
    private final LatePayments latePayments;
    private final SeatHolds holds;
    private final EventPublisher events;
    private final TransactionTemplate transaction;
    private final BookingProperties properties;
    private final Clock clock;

    public BookingService(BookingRepository bookings, ScreeningRepository screenings, LatePayments latePayments,
            SeatHolds holds, EventPublisher events, TransactionTemplate transaction, BookingProperties properties,
            Clock clock) {
        this.bookings = bookings;
        this.screenings = screenings;
        this.latePayments = latePayments;
        this.holds = holds;
        this.events = events;
        this.transaction = transaction;
        this.properties = properties;
        this.clock = clock;
    }

    public Booking create(UUID seatId, Customer customer) {
        Seat seat = findSeat(seatId);
        Booking booking = Booking.create(findScreening(seat), seat, customer, clock.instant(),
                properties.holdDuration());

        if (!holds.tryHold(seatId, booking.id(), properties.holdDuration())) {
            throw new SeatUnavailableException(seatId);
        }
        try {
            transaction.executeWithoutResult(status -> {
                bookings.add(booking);
                events.publish(created(booking));
            });
        }
        catch (RuntimeException ex) {
            holds.release(seatId, booking.id());
            throw ex;
        }
        return booking;
    }

    @Transactional
    public void paymentSucceeded(UUID bookingId, UUID paymentId) {
        Booking booking = change(bookingId, Booking::confirm, this::confirmed);
        if (booking.isClosed() && latePayments.recordIfAbsent(paymentId, booking, clock.instant())) {
            events.publish(refundRequested(booking, paymentId));
        }
    }

    public void paymentFailed(UUID bookingId) {
        closeAndRelease(bookingId, Booking::cancel, this::cancelled);
    }

    public void expire(UUID bookingId) {
        closeAndRelease(bookingId, Booking::expire, this::expired);
    }

    public List<UUID> findOverdue() {
        return bookings.findPendingWithHoldExpiredAt(clock.instant(), EXPIRY_BATCH_SIZE);
    }

    public Booking get(UUID bookingId, Requester requester) {
        return bookings.find(bookingId)
                .filter(booking -> requester.admin() || booking.isOwnedBy(requester.accountId()))
                .orElseThrow(() -> new NotFoundException("Booking", bookingId));
    }

    private void closeAndRelease(UUID bookingId, Predicate<Booking> close, Function<Booking, IntegrationEvent> event) {
        Booking booking = transaction.execute(status -> change(bookingId, close, event));
        holds.release(booking.seatId(), bookingId);
    }

    private Booking change(UUID bookingId, Predicate<Booking> change, Function<Booking, IntegrationEvent> event) {
        Booking booking = bookings.findForUpdate(bookingId)
                .orElseThrow(() -> new NotFoundException("Booking", bookingId));
        if (change.test(booking)) {
            bookings.update(booking);
            events.publish(event.apply(booking));
        }
        return booking;
    }

    private Seat findSeat(UUID seatId) {
        return screenings.findSeat(seatId).orElseThrow(() -> new NotFoundException("Seat", seatId));
    }

    private Screening findScreening(Seat seat) {
        return screenings.find(seat.screeningId())
                .orElseThrow(() -> new NotFoundException("Screening", seat.screeningId()));
    }

    private BookingCreated created(Booking booking) {
        return new BookingCreated(UUID.randomUUID(), booking.createdAt(), booking.id(), booking.price().amount(),
                booking.price().currency().getCurrencyCode(), booking.holdExpiresAt());
    }

    private BookingConfirmed confirmed(Booking booking) {
        Seat seat = findSeat(booking.seatId());
        Screening screening = findScreening(seat);
        return new BookingConfirmed(UUID.randomUUID(), clock.instant(), booking.id(), booking.customerEmail(),
                screening.movie(), screening.room(), screening.startsAt(), seat.row(), seat.number());
    }

    private BookingCancelled cancelled(Booking booking) {
        Screening screening = findScreening(findSeat(booking.seatId()));
        return new BookingCancelled(UUID.randomUUID(), clock.instant(), booking.id(), booking.customerEmail(),
                screening.movie(), screening.startsAt());
    }

    private RefundRequested refundRequested(Booking booking, UUID paymentId) {
        Screening screening = findScreening(findSeat(booking.seatId()));
        return new RefundRequested(UUID.randomUUID(), clock.instant(), booking.id(), paymentId,
                booking.customerEmail(), screening.movie(), screening.startsAt());
    }

    private BookingExpired expired(Booking booking) {
        Screening screening = findScreening(findSeat(booking.seatId()));
        return new BookingExpired(UUID.randomUUID(), clock.instant(), booking.id(), booking.customerEmail(),
                screening.movie(), screening.startsAt());
    }

}
