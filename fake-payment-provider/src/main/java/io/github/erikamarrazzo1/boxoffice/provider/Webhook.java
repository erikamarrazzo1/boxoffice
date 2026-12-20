package io.github.erikamarrazzo1.boxoffice.provider;

import java.time.Instant;
import java.util.UUID;

record Webhook(UUID eventId, String type, UUID paymentId, String reference, Instant occurredAt) {
}
