package io.github.erikamarrazzo1.boxoffice.booking.domain;

import java.util.UUID;

public record Seat(UUID id, UUID screeningId, int row, int number) {
}
