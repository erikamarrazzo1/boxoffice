package io.github.erikamarrazzo1.boxoffice.payments.application;

import io.github.erikamarrazzo1.boxoffice.payments.domain.Payment;

/** The external payment provider. The outcome of a request arrives later, through a webhook. */
public interface PaymentProvider {

    /** Safe to repeat for the same payment: the provider charges it only once. */
    void request(Payment payment);

}
