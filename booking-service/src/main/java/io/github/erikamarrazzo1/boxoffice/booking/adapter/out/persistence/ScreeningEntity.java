package io.github.erikamarrazzo1.boxoffice.booking.adapter.out.persistence;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Currency;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import io.github.erikamarrazzo1.boxoffice.booking.domain.Money;
import io.github.erikamarrazzo1.boxoffice.booking.domain.Screening;

@Entity
@Table(name = "screenings")
class ScreeningEntity {

    @Id
    private UUID id;
    private String movie;
    private String room;
    private Instant startsAt;
    private BigDecimal price;
    private String currency;

    protected ScreeningEntity() {
    }

    ScreeningEntity(Screening screening) {
        this.id = screening.id();
        this.movie = screening.movie();
        this.room = screening.room();
        this.startsAt = screening.startsAt();
        this.price = screening.price().amount();
        this.currency = screening.price().currency().getCurrencyCode();
    }

    Screening toDomain() {
        return new Screening(id, movie, room, startsAt, new Money(price, Currency.getInstance(currency)));
    }

}
