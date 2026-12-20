package io.github.erikamarrazzo1.boxoffice.events;

import java.time.Instant;
import java.util.UUID;

/** A fact published by one service for the others. {@code eventId} identifies it across redeliveries. */
public interface IntegrationEvent {

    UUID eventId();

    Instant occurredAt();

    UUID bookingId();

}
