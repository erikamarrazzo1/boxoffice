package io.github.erikamarrazzo1.boxoffice.payments.adapter.in.kafka;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import io.github.erikamarrazzo1.boxoffice.payments.application.PaymentService;
import io.github.erikamarrazzo1.boxoffice.events.BookingCreated;
import io.github.erikamarrazzo1.boxoffice.events.Messaging;

@Component
class BookingEventsListener {

    private final PaymentService payments;
    private final JsonMapper json;

    BookingEventsListener(PaymentService payments, JsonMapper json) {
        this.payments = payments;
        this.json = json;
    }

    @KafkaListener(topics = Messaging.BOOKING_EVENTS_TOPIC)
    void on(@Payload String payload, @Header(Messaging.EVENT_TYPE_HEADER) String eventType) {
        if (eventType.equals(BookingCreated.class.getSimpleName())) {
            BookingCreated event = json.readValue(payload, BookingCreated.class);
            payments.requestPayment(event.bookingId(), event.amount(), event.currency(),
                    event.holdExpiresAt());
        }
    }

}
