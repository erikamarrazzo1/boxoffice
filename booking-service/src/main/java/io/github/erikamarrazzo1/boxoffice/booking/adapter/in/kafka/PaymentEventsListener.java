package io.github.erikamarrazzo1.boxoffice.booking.adapter.in.kafka;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import io.github.erikamarrazzo1.boxoffice.booking.application.BookingService;
import io.github.erikamarrazzo1.boxoffice.events.Messaging;
import io.github.erikamarrazzo1.boxoffice.events.PaymentFailed;
import io.github.erikamarrazzo1.boxoffice.events.PaymentSucceeded;

@Component
class PaymentEventsListener {

    private static final Logger log = LoggerFactory.getLogger(PaymentEventsListener.class);

    private final BookingService bookings;
    private final JsonMapper json;

    PaymentEventsListener(BookingService bookings, JsonMapper json) {
        this.bookings = bookings;
        this.json = json;
    }

    @KafkaListener(topics = Messaging.PAYMENT_EVENTS_TOPIC)
    void on(@Payload String payload, @Header(Messaging.EVENT_TYPE_HEADER) String eventType) {
        switch (eventType) {
            case "PaymentSucceeded" -> {
                PaymentSucceeded event = json.readValue(payload, PaymentSucceeded.class);
                bookings.paymentSucceeded(event.bookingId(), event.paymentId());
            }
            case "PaymentFailed" -> bookings.paymentFailed(json.readValue(payload, PaymentFailed.class).bookingId());
            default -> log.debug("Ignoring {}", eventType);
        }
    }

}
