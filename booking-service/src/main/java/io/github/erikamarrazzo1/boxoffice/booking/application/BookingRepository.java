package io.github.erikamarrazzo1.boxoffice.booking.application;

import java.util.Optional;
import java.util.UUID;

import io.github.erikamarrazzo1.boxoffice.booking.domain.Booking;
import io.github.erikamarrazzo1.boxoffice.booking.domain.SeatUnavailableException;

public interface BookingRepository {

    /** @throws SeatUnavailableException if the seat already has a pending or confirmed booking */
    void add(Booking booking);

    void update(Booking booking);

    Optional<Booking> find(UUID id);

    /** Locks the booking until the end of the transaction, so that concurrent changes are serialized. */
    Optional<Booking> findForUpdate(UUID id);

}
