package io.github.erikamarrazzo1.boxoffice.booking.application;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.erikamarrazzo1.boxoffice.booking.domain.Booking;
import io.github.erikamarrazzo1.boxoffice.booking.domain.Screening;
import io.github.erikamarrazzo1.boxoffice.booking.domain.Seat;
import io.github.erikamarrazzo1.boxoffice.booking.domain.SeatUnavailableException;
import io.github.erikamarrazzo1.boxoffice.events.BookingConfirmed;
import io.github.erikamarrazzo1.boxoffice.events.BookingCreated;

@Service
public class BookingService {

    private final BookingRepository bookings;
    private final ScreeningRepository screenings;
    private final SeatHolds holds;
    private final EventPublisher events;
    private final TransactionTemplate transaction;
    private final BookingProperties properties;
    private final Clock clock;

    public BookingService(BookingRepository bookings, ScreeningRepository screenings, SeatHolds holds,
            EventPublisher events, TransactionTemplate transaction, BookingProperties properties, Clock clock) {
        this.bookings = bookings;
        this.screenings = screenings;
        this.holds = holds;
        this.events = events;
        this.transaction = transaction;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * Books a seat in two steps. The Redis hold turns away most competing requests cheaply; the unique
     * index in the database is what guarantees that a seat never has two active bookings.
     */
    public Booking create(UUID seatId, String customerEmail) {
        Seat seat = findSeat(seatId);
        Booking booking = Booking.create(findScreening(seat), seat, customerEmail, clock.instant(),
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
    public void confirm(UUID bookingId) {
        Booking booking = bookings.findForUpdate(bookingId)
                .orElseThrow(() -> new NotFoundException("Booking", bookingId));
        if (booking.confirm()) {
            bookings.update(booking);
            events.publish(confirmed(booking));
        }
    }

    public Booking get(UUID bookingId) {
        return bookings.find(bookingId).orElseThrow(() -> new NotFoundException("Booking", bookingId));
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
        Instant now = clock.instant();
        return new BookingConfirmed(UUID.randomUUID(), now, booking.id(), booking.customerEmail(),
                screening.movie(), screening.room(), screening.startsAt(), seat.row(), seat.number());
    }

}
