package io.github.erikamarrazzo1.boxoffice.booking.application;

import java.time.Instant;
import java.util.UUID;

import io.github.erikamarrazzo1.boxoffice.booking.domain.Booking;

public interface LatePayments {

    boolean recordIfAbsent(UUID paymentId, Booking booking, Instant recordedAt);

}
