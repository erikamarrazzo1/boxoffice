package io.github.erikamarrazzo1.boxoffice.booking.domain;

import java.util.UUID;

public record Account(UUID id, String email, String passwordHash, Role role) {
}
