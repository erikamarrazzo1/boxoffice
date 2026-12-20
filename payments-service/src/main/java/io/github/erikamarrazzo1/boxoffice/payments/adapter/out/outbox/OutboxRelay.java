package io.github.erikamarrazzo1.boxoffice.payments.adapter.out.outbox;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import org.apache.kafka.clients.producer.ProducerRecord;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import io.github.erikamarrazzo1.boxoffice.events.Messaging;

/**
 * Sends stored events to Kafka in order. Delivery is at least once: if the process stops between the
 * send and the commit, the same events are sent again, so consumers must be idempotent.
 */
@Component
class OutboxRelay {

    private static final int BATCH_SIZE = 100;

    private final JdbcClient jdbc;
    private final KafkaTemplate<String, String> kafka;

    OutboxRelay(JdbcClient jdbc, KafkaTemplate<String, String> kafka) {
        this.jdbc = jdbc;
        this.kafka = kafka;
    }

    @Scheduled(fixedDelayString = "${payments.outbox.poll-interval:500ms}")
    @Transactional
    public void publishPending() {
        // One relay at a time, even with several instances: parallel relays could reorder events.
        boolean locked = jdbc.sql("select pg_try_advisory_xact_lock(hashtext('outbox-relay'))")
                .query(Boolean.class).single();
        if (!locked) {
            return;
        }
        List<OutboxMessage> messages = jdbc.sql("""
                select position, event_type, topic, message_key, payload from outbox_events
                where published_at is null order by position limit :limit
                """)
                .param("limit", BATCH_SIZE)
                .query(OutboxMessage.class).list();
        if (messages.isEmpty()) {
            return;
        }
        // A failed send throws here and leaves the whole batch unpublished, to be retried.
        CompletableFuture.allOf(messages.stream().map(this::send).toArray(CompletableFuture[]::new)).join();
        jdbc.sql("update outbox_events set published_at = now() where position in (:positions)")
                .param("positions", messages.stream().map(OutboxMessage::position).toList())
                .update();
    }

    private CompletableFuture<?> send(OutboxMessage message) {
        var producerRecord = new ProducerRecord<>(message.topic(), message.messageKey(), message.payload());
        producerRecord.headers().add(Messaging.EVENT_TYPE_HEADER, message.eventType().getBytes(StandardCharsets.UTF_8));
        return kafka.send(producerRecord);
    }

    record OutboxMessage(long position, String eventType, String topic, String messageKey, String payload) {
    }

}
