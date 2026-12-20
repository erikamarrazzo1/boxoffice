package io.github.erikamarrazzo1.boxoffice.notifications.adapter.in.kafka;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import io.github.erikamarrazzo1.boxoffice.notifications.application.NotificationService;
import io.github.erikamarrazzo1.boxoffice.events.BookingConfirmed;
import io.github.erikamarrazzo1.boxoffice.events.Messaging;

@Component
class BookingEventsListener {

    private final NotificationService notifications;
    private final JsonMapper json;

    BookingEventsListener(NotificationService notifications, JsonMapper json) {
        this.notifications = notifications;
        this.json = json;
    }

    @KafkaListener(topics = Messaging.BOOKING_EVENTS_TOPIC)
    void on(@Payload String payload, @Header(Messaging.EVENT_TYPE_HEADER) String eventType) {
        if (eventType.equals(BookingConfirmed.class.getSimpleName())) {
            notifications.bookingConfirmed(json.readValue(payload, BookingConfirmed.class));
        }
    }

}
