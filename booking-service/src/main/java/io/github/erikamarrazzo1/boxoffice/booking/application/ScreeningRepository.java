package io.github.erikamarrazzo1.boxoffice.booking.application;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import io.github.erikamarrazzo1.boxoffice.booking.domain.Screening;
import io.github.erikamarrazzo1.boxoffice.booking.domain.Seat;

public interface ScreeningRepository {

    void add(Screening screening, List<Seat> seats);

    List<Screening> findAll();

    Optional<Screening> find(UUID id);

    Optional<Seat> findSeat(UUID seatId);

    List<SeatAvailability> findSeats(UUID screeningId);

    record SeatAvailability(Seat seat, boolean available) {
    }

}
