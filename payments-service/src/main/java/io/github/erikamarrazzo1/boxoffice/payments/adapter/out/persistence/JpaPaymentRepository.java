package io.github.erikamarrazzo1.boxoffice.payments.adapter.out.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

import org.springframework.stereotype.Repository;

import io.github.erikamarrazzo1.boxoffice.payments.application.PaymentRepository;
import io.github.erikamarrazzo1.boxoffice.payments.domain.Payment;

@Repository
class JpaPaymentRepository implements PaymentRepository {

    private final EntityManager entityManager;

    JpaPaymentRepository(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public void add(Payment payment) {
        entityManager.persist(new PaymentEntity(payment));
    }

    @Override
    public void update(Payment payment) {
        entityManager.find(PaymentEntity.class, payment.id()).updateFrom(payment);
    }

    @Override
    public Optional<Payment> findByBooking(UUID bookingId) {
        return entityManager.createQuery("select p from PaymentEntity p where p.bookingId = :bookingId", PaymentEntity.class)
                .setParameter("bookingId", bookingId)
                .getResultList().stream().findFirst().map(PaymentEntity::toDomain);
    }

    @Override
    public Optional<Payment> findForUpdate(UUID id) {
        return Optional.ofNullable(entityManager.find(PaymentEntity.class, id, LockModeType.PESSIMISTIC_WRITE))
                .map(PaymentEntity::toDomain);
    }

    @Override
    public List<Payment> findDueForCheck(Instant instant, int limit) {
        return entityManager.createQuery("""
                select p from PaymentEntity p where p.nextCheckAt <= :instant order by p.nextCheckAt
                """, PaymentEntity.class)
                .setParameter("instant", instant)
                .setMaxResults(limit)
                .getResultList().stream().map(PaymentEntity::toDomain).toList();
    }

}
