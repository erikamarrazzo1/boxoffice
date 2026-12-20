package io.github.erikamarrazzo1.boxoffice.booking.adapter.in.web;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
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

import io.github.erikamarrazzo1.boxoffice.booking.application.BookingService;
import io.github.erikamarrazzo1.boxoffice.booking.domain.Booking;
import io.github.erikamarrazzo1.boxoffice.booking.domain.BookingStatus;

@RestController
@RequestMapping("/api/bookings")
class BookingController {

    private final BookingService bookings;

    BookingController(BookingService bookings) {
        this.bookings = bookings;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    ResponseEntity<BookingResponse> create(@Valid @RequestBody CreateBookingRequest request) {
        Booking booking = bookings.create(request.seatId(), request.customerEmail());
        return ResponseEntity.created(URI.create("/api/bookings/" + booking.id())).body(BookingResponse.of(booking));
    }

    @GetMapping("/{id}")
    BookingResponse get(@PathVariable UUID id) {
        return BookingResponse.of(bookings.get(id));
    }

    record CreateBookingRequest(
            @NotNull UUID seatId,
            @Schema(example = "ada@example.com") @NotBlank @Email @Size(max = 254) String customerEmail) {
    }

    record BookingResponse(UUID id, UUID seatId, BookingStatus status, BigDecimal price, String currency,
            Instant holdExpiresAt) {

        static BookingResponse of(Booking booking) {
            return new BookingResponse(booking.id(), booking.seatId(), booking.status(), booking.price().amount(),
                    booking.price().currency().getCurrencyCode(), booking.holdExpiresAt());
        }

    }

}
