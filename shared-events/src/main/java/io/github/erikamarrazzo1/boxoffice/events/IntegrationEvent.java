package io.github.erikamarrazzo1.boxoffice.events;

import java.time.Instant;
import java.util.UUID;

public interface IntegrationEvent {

    UUID eventId();

    Instant occurredAt();

    UUID bookingId();

}
