package io.github.erikamarrazzo1.boxoffice.booking.application;

import io.github.erikamarrazzo1.boxoffice.events.IntegrationEvent;

public interface EventPublisher {

    void publish(IntegrationEvent event);

}
