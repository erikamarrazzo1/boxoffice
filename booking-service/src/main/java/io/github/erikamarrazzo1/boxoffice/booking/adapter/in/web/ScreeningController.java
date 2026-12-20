package io.github.erikamarrazzo1.boxoffice.booking.adapter.in.web;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.util.Currency;
import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.github.erikamarrazzo1.boxoffice.booking.application.ScreeningRepository.SeatAvailability;
import io.github.erikamarrazzo1.boxoffice.booking.application.ScreeningService;
import io.github.erikamarrazzo1.boxoffice.booking.domain.Money;
import io.github.erikamarrazzo1.boxoffice.booking.domain.Screening;

@RestController
@RequestMapping("/api/screenings")
class ScreeningController {

    private final ScreeningService screenings;

    ScreeningController(ScreeningService screenings) {
        this.screenings = screenings;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    ResponseEntity<ScreeningResponse> schedule(@Valid @RequestBody ScheduleScreeningRequest request) {
        Screening screening = screenings.schedule(request.movie(), request.room(), request.startsAt(),
                new Money(request.price(), request.currency()), request.rows(), request.seatsPerRow());
        return ResponseEntity.created(URI.create("/api/screenings/" + screening.id() + "/seats"))
                .body(ScreeningResponse.of(screening));
    }

    @GetMapping
    List<ScreeningResponse> list() {
        return screenings.list().stream().map(ScreeningResponse::of).toList();
    }

    @GetMapping("/{id}/seats")
    List<SeatResponse> seats(@PathVariable UUID id) {
        return screenings.seats(id).stream().map(SeatResponse::of).toList();
    }

    record ScheduleScreeningRequest(
            @Schema(example = "Metropolis") @NotBlank @Size(max = 200) String movie,
            @Schema(example = "Room 1") @NotBlank @Size(max = 50) String room,
            @Schema(example = "2035-01-01T20:30:00Z") @NotNull @Future Instant startsAt,
            @Schema(example = "9.50") @NotNull @Positive @Digits(integer = 8, fraction = 2) BigDecimal price,
            @Schema(type = "string", example = "EUR") @NotNull Currency currency,
            @Schema(example = "2") @Min(1) @Max(50) int rows,
            @Schema(example = "3") @Min(1) @Max(50) int seatsPerRow) {
    }

    record ScreeningResponse(UUID id, String movie, String room, Instant startsAt, BigDecimal price, String currency) {

        static ScreeningResponse of(Screening screening) {
            return new ScreeningResponse(screening.id(), screening.movie(), screening.room(), screening.startsAt(),
                    screening.price().amount(), screening.price().currency().getCurrencyCode());
        }

    }

    record SeatResponse(UUID id, int row, int number, boolean available) {

        static SeatResponse of(SeatAvailability seat) {
            return new SeatResponse(seat.seat().id(), seat.seat().row(), seat.seat().number(), seat.available());
        }

    }

}
