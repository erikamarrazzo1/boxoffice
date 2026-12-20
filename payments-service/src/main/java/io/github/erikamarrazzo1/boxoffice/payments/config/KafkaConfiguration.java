package io.github.erikamarrazzo1.boxoffice.payments.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.ExponentialBackOff;

import io.github.erikamarrazzo1.boxoffice.events.Messaging;

@Configuration(proxyBeanMethods = false)
class KafkaConfiguration {

    private static final int PARTITIONS = 3;
    private static final String DEAD_LETTER_TOPIC = Messaging.BOOKING_EVENTS_TOPIC + ".payments-service.dlt";

    @Bean
    NewTopic bookingEventsTopic() {
        return TopicBuilder.name(Messaging.BOOKING_EVENTS_TOPIC).partitions(PARTITIONS).build();
    }

    /** Also declared here so that this service can start before the one that publishes to it. */
    @Bean
    NewTopic paymentEventsTopic() {
        return TopicBuilder.name(Messaging.PAYMENT_EVENTS_TOPIC).partitions(PARTITIONS).build();
    }

    @Bean
    NewTopic deadLetterTopic() {
        return TopicBuilder.name(DEAD_LETTER_TOPIC).partitions(1).build();
    }

    /** Retries with backoff, then sets the message aside: a booking event must never be silently dropped. */
    @Bean
    DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<String, String> kafka) {
        var recoverer = new DeadLetterPublishingRecoverer(kafka,
                (message, ex) -> new TopicPartition(DEAD_LETTER_TOPIC, 0));
        var backOff = new ExponentialBackOff(500, 2);
        backOff.setMaxAttempts(5);
        return new DefaultErrorHandler(recoverer, backOff);
    }

}
