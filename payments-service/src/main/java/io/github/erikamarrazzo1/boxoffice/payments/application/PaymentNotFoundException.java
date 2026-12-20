package io.github.erikamarrazzo1.boxoffice.payments.application;

import java.util.UUID;

public class PaymentNotFoundException extends RuntimeException {

    public PaymentNotFoundException(UUID paymentId) {
        super("Payment %s not found".formatted(paymentId));
    }

}
