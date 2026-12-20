package io.github.erikamarrazzo1.boxoffice.booking.adapter.out.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.stereotype.Repository;

import io.github.erikamarrazzo1.boxoffice.booking.application.BookingRepository;
import io.github.erikamarrazzo1.boxoffice.booking.domain.Booking;
import io.github.erikamarrazzo1.boxoffice.booking.domain.BookingStatus;
import io.github.erikamarrazzo1.boxoffice.booking.domain.SeatUnavailableException;

@Repository
class JpaBookingRepository implements BookingRepository {

    private static final String ACTIVE_SEAT_INDEX = "uq_bookings_active_seat";

    private final EntityManager entityManager;

    JpaBookingRepository(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public void add(Booking booking) {
        try {
            entityManager.persist(new BookingEntity(booking));
            entityManager.flush();
        }
        catch (ConstraintViolationException ex) {
            if (ACTIVE_SEAT_INDEX.equals(ex.getConstraintName())) {
                throw new SeatUnavailableException(booking.seatId());
            }
            throw ex;
        }
    }

    @Override
    public void update(Booking booking) {
        entityManager.find(BookingEntity.class, booking.id()).updateFrom(booking);
    }

    @Override
    public Optional<Booking> find(UUID id) {
        return Optional.ofNullable(entityManager.find(BookingEntity.class, id)).map(BookingEntity::toDomain);
    }

    @Override
    public Optional<Booking> findForUpdate(UUID id) {
        return Optional.ofNullable(entityManager.find(BookingEntity.class, id, LockModeType.PESSIMISTIC_WRITE))
                .map(BookingEntity::toDomain);
    }

    @Override
    public List<UUID> findPendingWithHoldExpiredAt(Instant instant, int limit) {
        return entityManager.createQuery("""
                select b.id from BookingEntity b
                where b.status = :pending and b.holdExpiresAt <= :instant order by b.holdExpiresAt
                """, UUID.class)
                .setParameter("pending", BookingStatus.PENDING)
                .setParameter("instant", instant)
                .setMaxResults(limit)
                .getResultList();
    }

}
