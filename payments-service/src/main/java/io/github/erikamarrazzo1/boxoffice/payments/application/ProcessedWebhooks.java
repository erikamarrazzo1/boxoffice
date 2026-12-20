package io.github.erikamarrazzo1.boxoffice.payments.application;

import java.util.UUID;

public interface ProcessedWebhooks {

    boolean markProcessed(UUID eventId);

}
