package io.github.erikamarrazzo1.boxoffice.notifications.adapter.in.kafka;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import io.github.erikamarrazzo1.boxoffice.notifications.application.NotificationService;
import io.github.erikamarrazzo1.boxoffice.events.BookingCancelled;
import io.github.erikamarrazzo1.boxoffice.events.BookingConfirmed;
import io.github.erikamarrazzo1.boxoffice.events.BookingExpired;
import io.github.erikamarrazzo1.boxoffice.events.Messaging;
import io.github.erikamarrazzo1.boxoffice.events.RefundRequested;

@Component
class BookingEventsListener {

    private static final Logger log = LoggerFactory.getLogger(BookingEventsListener.class);

    private final NotificationService notifications;
    private final JsonMapper json;

    BookingEventsListener(NotificationService notifications, JsonMapper json) {
        this.notifications = notifications;
        this.json = json;
    }

    @KafkaListener(topics = Messaging.BOOKING_EVENTS_TOPIC)
    void on(@Payload String payload, @Header(Messaging.EVENT_TYPE_HEADER) String eventType) {
        switch (eventType) {
            case "BookingConfirmed" -> notifications.bookingConfirmed(json.readValue(payload, BookingConfirmed.class));
            case "BookingCancelled" -> notifications.bookingCancelled(json.readValue(payload, BookingCancelled.class));
            case "BookingExpired" -> notifications.bookingExpired(json.readValue(payload, BookingExpired.class));
            case "RefundRequested" -> notifications.refundRequested(json.readValue(payload, RefundRequested.class));
            default -> log.debug("Ignoring {}", eventType);
        }
    }

}
