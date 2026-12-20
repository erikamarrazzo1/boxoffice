package io.github.erikamarrazzo1.boxoffice.payments.application;

import io.github.erikamarrazzo1.boxoffice.payments.domain.Payment;

public interface PaymentProvider {

    void request(Payment payment);

}
