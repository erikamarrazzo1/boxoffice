package io.github.erikamarrazzo1.boxoffice.booking.application;

import java.util.UUID;

public record Requester(UUID accountId, boolean admin) {
}
