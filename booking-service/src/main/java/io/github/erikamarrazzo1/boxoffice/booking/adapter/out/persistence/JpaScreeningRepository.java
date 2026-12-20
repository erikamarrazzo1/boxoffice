package io.github.erikamarrazzo1.boxoffice.booking.adapter.out.persistence;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import jakarta.persistence.EntityManager;

import org.springframework.stereotype.Repository;

import io.github.erikamarrazzo1.boxoffice.booking.application.ScreeningRepository;
import io.github.erikamarrazzo1.boxoffice.booking.domain.BookingStatus;
import io.github.erikamarrazzo1.boxoffice.booking.domain.Screening;
import io.github.erikamarrazzo1.boxoffice.booking.domain.Seat;

@Repository
class JpaScreeningRepository implements ScreeningRepository {

    private final EntityManager entityManager;

    JpaScreeningRepository(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public void add(Screening screening, List<Seat> seats) {
        entityManager.persist(new ScreeningEntity(screening));
        // Seats reference the screening by id only, so Hibernate cannot infer the insert order.
        entityManager.flush();
        seats.forEach(seat -> entityManager.persist(new SeatEntity(seat)));
    }

    @Override
    public List<Screening> findAll() {
        return entityManager.createQuery("select s from ScreeningEntity s order by s.startsAt, s.id", ScreeningEntity.class)
                .getResultList().stream().map(ScreeningEntity::toDomain).toList();
    }

    @Override
    public Optional<Screening> find(UUID id) {
        return Optional.ofNullable(entityManager.find(ScreeningEntity.class, id)).map(ScreeningEntity::toDomain);
    }

    @Override
    public Optional<Seat> findSeat(UUID seatId) {
        return Optional.ofNullable(entityManager.find(SeatEntity.class, seatId)).map(SeatEntity::toDomain);
    }

    @Override
    public List<SeatAvailability> findSeats(UUID screeningId) {
        Set<UUID> taken = new HashSet<>(entityManager.createQuery("""
                select b.seatId from BookingEntity b
                where b.status in :active
                and b.seatId in (select s.id from SeatEntity s where s.screeningId = :screeningId)
                """, UUID.class)
                .setParameter("active", List.of(BookingStatus.PENDING, BookingStatus.CONFIRMED))
                .setParameter("screeningId", screeningId)
                .getResultList());
        return entityManager.createQuery("""
                select s from SeatEntity s where s.screeningId = :screeningId order by s.seatRow, s.seatNumber
                """, SeatEntity.class)
                .setParameter("screeningId", screeningId)
                .getResultList().stream()
                .map(SeatEntity::toDomain)
                .map(seat -> new SeatAvailability(seat, !taken.contains(seat.id())))
                .toList();
    }

}
