package io.github.erikamarrazzo1.boxoffice.payments.application;

import java.util.Optional;
import java.util.UUID;

import io.github.erikamarrazzo1.boxoffice.payments.domain.Payment;

public interface PaymentRepository {

    void add(Payment payment);

    void update(Payment payment);

    Optional<Payment> findByBooking(UUID bookingId);

    /** Locks the payment until the end of the transaction, so that concurrent changes are serialized. */
    Optional<Payment> findForUpdate(UUID id);

}
