package io.github.erikamarrazzo1.boxoffice.payments.application;

import java.util.UUID;

import io.github.erikamarrazzo1.boxoffice.payments.domain.Payment;

public interface PaymentProvider {

    void request(Payment payment);

    ProviderStatus findStatus(UUID paymentId);

    void refund(UUID paymentId);

}
