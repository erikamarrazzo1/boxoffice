package io.github.erikamarrazzo1.boxoffice.payments.adapter.in.kafka;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import io.github.erikamarrazzo1.boxoffice.payments.application.PaymentService;
import io.github.erikamarrazzo1.boxoffice.events.BookingCreated;
import io.github.erikamarrazzo1.boxoffice.events.Messaging;
import io.github.erikamarrazzo1.boxoffice.events.RefundRequested;

@Component
class BookingEventsListener {

    private static final Logger log = LoggerFactory.getLogger(BookingEventsListener.class);

    private final PaymentService payments;
    private final JsonMapper json;

    BookingEventsListener(PaymentService payments, JsonMapper json) {
        this.payments = payments;
        this.json = json;
    }

    @KafkaListener(topics = Messaging.BOOKING_EVENTS_TOPIC)
    void on(@Payload String payload, @Header(Messaging.EVENT_TYPE_HEADER) String eventType) {
        switch (eventType) {
            case "BookingCreated" -> {
                BookingCreated event = json.readValue(payload, BookingCreated.class);
                payments.requestPayment(event.bookingId(), event.amount(), event.currency(), event.holdExpiresAt());
            }
            case "RefundRequested" -> payments.requestRefund(json.readValue(payload, RefundRequested.class).paymentId());
            default -> log.debug("Ignoring {}", eventType);
        }
    }

}
