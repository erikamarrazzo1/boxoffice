package io.github.erikamarrazzo1.boxoffice.booking.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.erikamarrazzo1.boxoffice.booking.application.ScreeningRepository.SeatAvailability;
import io.github.erikamarrazzo1.boxoffice.booking.domain.Money;
import io.github.erikamarrazzo1.boxoffice.booking.domain.Screening;
import io.github.erikamarrazzo1.boxoffice.booking.domain.Seat;

@Service
public class ScreeningService {

    private final ScreeningRepository screenings;

    public ScreeningService(ScreeningRepository screenings) {
        this.screenings = screenings;
    }

    @Transactional
    public Screening schedule(String movie, String room, Instant startsAt, Money price, int rows, int seatsPerRow) {
        Screening screening = new Screening(UUID.randomUUID(), movie, room, startsAt, price);
        List<Seat> seats = IntStream.rangeClosed(1, rows).boxed()
                .flatMap(row -> IntStream.rangeClosed(1, seatsPerRow)
                        .mapToObj(number -> new Seat(UUID.randomUUID(), screening.id(), row, number)))
                .toList();
        screenings.add(screening, seats);
        return screening;
    }

    public List<Screening> list() {
        return screenings.findAll();
    }

    public List<SeatAvailability> seats(UUID screeningId) {
        if (screenings.find(screeningId).isEmpty()) {
            throw new NotFoundException("Screening", screeningId);
        }
        return screenings.findSeats(screeningId);
    }

}
