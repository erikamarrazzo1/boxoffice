package io.github.erikamarrazzo1.boxoffice.payments.adapter.out.persistence;

import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import io.github.erikamarrazzo1.boxoffice.payments.application.ProcessedWebhooks;

@Repository
class JdbcProcessedWebhooks implements ProcessedWebhooks {

    private final JdbcClient jdbc;

    JdbcProcessedWebhooks(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** With two simultaneous deliveries, the second insert waits for the first transaction to finish. */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean markProcessed(UUID eventId) {
        return jdbc.sql("insert into processed_webhooks (event_id) values (:eventId) on conflict do nothing")
                .param("eventId", eventId)
                .update() == 1;
    }

}
