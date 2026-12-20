package io.github.erikamarrazzo1.boxoffice.booking.adapter.in.kafka;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import io.github.erikamarrazzo1.boxoffice.booking.application.BookingService;
import io.github.erikamarrazzo1.boxoffice.events.Messaging;
import io.github.erikamarrazzo1.boxoffice.events.PaymentSucceeded;

@Component
class PaymentEventsListener {

    private final BookingService bookings;
    private final JsonMapper json;

    PaymentEventsListener(BookingService bookings, JsonMapper json) {
        this.bookings = bookings;
        this.json = json;
    }

    @KafkaListener(topics = Messaging.PAYMENT_EVENTS_TOPIC)
    void on(@Payload String payload, @Header(Messaging.EVENT_TYPE_HEADER) String eventType) {
        if (eventType.equals(PaymentSucceeded.class.getSimpleName())) {
            bookings.confirm(json.readValue(payload, PaymentSucceeded.class).bookingId());
        }
    }

}
