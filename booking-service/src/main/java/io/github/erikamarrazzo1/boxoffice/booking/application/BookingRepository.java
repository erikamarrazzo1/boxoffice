package io.github.erikamarrazzo1.boxoffice.booking.application;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import io.github.erikamarrazzo1.boxoffice.booking.domain.Booking;

public interface BookingRepository {

    void add(Booking booking);

    void update(Booking booking);

    Optional<Booking> find(UUID id);

    Optional<Booking> findForUpdate(UUID id);

    List<UUID> findPendingWithHoldExpiredAt(Instant instant, int limit);

}
