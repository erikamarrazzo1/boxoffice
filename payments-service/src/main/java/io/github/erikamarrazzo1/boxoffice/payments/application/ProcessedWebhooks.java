package io.github.erikamarrazzo1.boxoffice.payments.application;

import java.util.UUID;

public interface ProcessedWebhooks {

    /**
     * Must be called in the transaction that handles the webhook, so that a failure forgets it again.
     *
     * @return {@code false} if this event was already processed
     */
    boolean markProcessed(UUID eventId);

}
