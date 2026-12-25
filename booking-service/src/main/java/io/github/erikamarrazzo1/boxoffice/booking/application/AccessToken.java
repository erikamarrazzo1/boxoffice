package io.github.erikamarrazzo1.boxoffice.booking.application;

import java.time.Duration;

public record AccessToken(String value, Duration expiresIn) {
}
