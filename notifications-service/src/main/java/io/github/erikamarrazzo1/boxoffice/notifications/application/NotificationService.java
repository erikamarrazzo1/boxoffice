package io.github.erikamarrazzo1.boxoffice.notifications.application;

import java.time.Clock;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import io.github.erikamarrazzo1.boxoffice.notifications.domain.Notification;
import io.github.erikamarrazzo1.boxoffice.events.BookingCancelled;
import io.github.erikamarrazzo1.boxoffice.events.BookingConfirmed;
import io.github.erikamarrazzo1.boxoffice.events.BookingExpired;
import io.github.erikamarrazzo1.boxoffice.events.RefundRequested;

@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);
    private static final DateTimeFormatter START_TIME = DateTimeFormatter
            .ofPattern("d MMMM yyyy 'at' HH:mm 'UTC'", Locale.ENGLISH).withZone(ZoneOffset.UTC);

    private final NotificationRepository notifications;
    private final Clock clock;

    public NotificationService(NotificationRepository notifications, Clock clock) {
        this.notifications = notifications;
        this.clock = clock;
    }

    public void bookingConfirmed(BookingConfirmed event) {
        send(new Notification(event.eventId(), event.bookingId(), event.customerEmail(),
                "Your booking for %s is confirmed".formatted(event.movie()),
                "%s, %s. Row %d, seat %d. Starts on %s.".formatted(event.movie(), event.room(), event.seatRow(),
                        event.seatNumber(), START_TIME.format(event.startsAt())),
                clock.instant()));
    }

    public void bookingCancelled(BookingCancelled event) {
        send(new Notification(event.eventId(), event.bookingId(), event.customerEmail(),
                "Your booking for %s was cancelled".formatted(event.movie()),
                "The payment for %s on %s failed and your seat has been released.".formatted(event.movie(),
                        START_TIME.format(event.startsAt())),
                clock.instant()));
    }

    public void bookingExpired(BookingExpired event) {
        send(new Notification(event.eventId(), event.bookingId(), event.customerEmail(),
                "Your booking for %s has expired".formatted(event.movie()),
                "We did not receive the payment for %s on %s in time and your seat has been released.".formatted(
                        event.movie(), START_TIME.format(event.startsAt())),
                clock.instant()));
    }

    public void refundRequested(RefundRequested event) {
        send(new Notification(event.eventId(), event.bookingId(), event.customerEmail(),
                "Your payment for %s will be refunded".formatted(event.movie()),
                "Your payment for %s on %s arrived after the booking was closed. We will refund it in full.".formatted(
                        event.movie(), START_TIME.format(event.startsAt())),
                clock.instant()));
    }

    public List<Notification> findByBooking(UUID bookingId) {
        return notifications.findByBooking(bookingId);
    }

    public List<Notification> findByBooking(UUID bookingId, String requesterEmail, boolean admin) {
        return findByBooking(bookingId).stream()
                .filter(notification -> admin || notification.recipient().equalsIgnoreCase(requesterEmail))
                .toList();
    }

    private void send(Notification notification) {
        if (notifications.addIfAbsent(notification)) {
            log.info("Sent notification for booking {}: {}", notification.bookingId(), notification.subject());
        }
        else {
            log.info("Event {} was already notified, ignoring it", notification.eventId());
        }
    }

}
