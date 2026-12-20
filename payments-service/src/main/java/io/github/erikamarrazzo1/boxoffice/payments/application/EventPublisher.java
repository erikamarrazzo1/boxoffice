package io.github.erikamarrazzo1.boxoffice.payments.application;

import io.github.erikamarrazzo1.boxoffice.events.IntegrationEvent;

public interface EventPublisher {

    /** Must be called in a transaction: the event is published if, and only if, it commits. */
    void publish(IntegrationEvent event);

}
