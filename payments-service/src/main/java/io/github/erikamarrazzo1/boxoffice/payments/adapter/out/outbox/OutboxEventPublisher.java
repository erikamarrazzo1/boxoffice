package io.github.erikamarrazzo1.boxoffice.payments.adapter.out.outbox;

import java.time.ZoneOffset;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import io.github.erikamarrazzo1.boxoffice.payments.application.EventPublisher;
import io.github.erikamarrazzo1.boxoffice.events.IntegrationEvent;
import io.github.erikamarrazzo1.boxoffice.events.Messaging;

/** Stores events in the caller's transaction; {@link OutboxRelay} sends them to Kafka. */
@Component
class OutboxEventPublisher implements EventPublisher {

    private final JdbcClient jdbc;
    private final JsonMapper json;

    OutboxEventPublisher(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void publish(IntegrationEvent event) {
        jdbc.sql("""
                insert into outbox_events (event_id, event_type, topic, message_key, payload, created_at)
                values (:eventId, :eventType, :topic, :key, :payload, :createdAt)
                """)
                .param("eventId", event.eventId())
                .param("eventType", event.getClass().getSimpleName())
                .param("topic", Messaging.PAYMENT_EVENTS_TOPIC)
                .param("key", event.bookingId().toString())
                .param("payload", json.writeValueAsString(event))
                .param("createdAt", event.occurredAt().atOffset(ZoneOffset.UTC))
                .update();
    }

}
