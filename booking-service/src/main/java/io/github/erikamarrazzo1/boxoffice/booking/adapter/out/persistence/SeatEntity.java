package io.github.erikamarrazzo1.boxoffice.booking.adapter.out.persistence;

import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import io.github.erikamarrazzo1.boxoffice.booking.domain.Seat;

@Entity
@Table(name = "seats")
class SeatEntity {

    @Id
    private UUID id;
    private UUID screeningId;
    private int seatRow;
    private int seatNumber;

    protected SeatEntity() {
    }

    SeatEntity(Seat seat) {
        this.id = seat.id();
        this.screeningId = seat.screeningId();
        this.seatRow = seat.row();
        this.seatNumber = seat.number();
    }

    Seat toDomain() {
        return new Seat(id, screeningId, seatRow, seatNumber);
    }

}
