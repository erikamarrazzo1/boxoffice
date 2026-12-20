package io.github.erikamarrazzo1.boxoffice.booking.domain;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Currency;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

class BookingTests {

    private static final Instant NOW = Instant.parse("2030-01-01T20:00:00Z");
    private static final Money PRICE = new Money(new BigDecimal("9.50"), Currency.getInstance("EUR"));
    private static final Duration HOLD = Duration.ofMinutes(10);

    @Test
    void newBookingIsPendingAndHeldForTheGivenDuration() {
        Booking booking = createFor(NOW.plusSeconds(1));

        assertThat(booking.status()).isEqualTo(BookingStatus.PENDING);
        assertThat(booking.price()).isEqualTo(PRICE);
        assertThat(booking.holdExpiresAt()).isEqualTo(NOW.plus(HOLD));
    }

    @Test
    void cannotBookAScreeningThatHasStarted() {
        assertThatExceptionOfType(ScreeningAlreadyStartedException.class).isThrownBy(() -> createFor(NOW));
    }

    @Test
    void confirmingTwiceChangesTheBookingOnce() {
        Booking booking = createFor(NOW.plusSeconds(1));

        assertThat(booking.confirm()).isTrue();
        assertThat(booking.confirm()).isFalse();
        assertThat(booking.status()).isEqualTo(BookingStatus.CONFIRMED);
    }

    @ParameterizedTest
    @EnumSource(value = BookingStatus.class, names = { "CANCELLED", "EXPIRED" })
    void aClosedBookingCannotBeConfirmed(BookingStatus status) {
        Booking booking = new Booking(UUID.randomUUID(), UUID.randomUUID(), "ada@example.com", PRICE, NOW,
                NOW.plus(HOLD), status);

        assertThatIllegalStateException().isThrownBy(booking::confirm);
        assertThat(booking.status()).isEqualTo(status);
    }

    @Test
    void onlyAPendingBookingCanBeCancelledOrExpired() {
        Booking cancelled = createFor(NOW.plusSeconds(1));
        Booking confirmed = createFor(NOW.plusSeconds(1));
        confirmed.confirm();

        assertThat(cancelled.cancel()).isTrue();
        assertThat(cancelled.expire()).isFalse();
        assertThat(cancelled.status()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(confirmed.cancel()).isFalse();
        assertThat(confirmed.expire()).isFalse();
        assertThat(confirmed.status()).isEqualTo(BookingStatus.CONFIRMED);
    }

    private static Booking createFor(Instant startsAt) {
        Screening screening = new Screening(UUID.randomUUID(), "Metropolis", "Room 1", startsAt, PRICE);
        Seat seat = new Seat(UUID.randomUUID(), screening.id(), 1, 1);
        return Booking.create(screening, seat, "ada@example.com", NOW, HOLD);
    }

}
