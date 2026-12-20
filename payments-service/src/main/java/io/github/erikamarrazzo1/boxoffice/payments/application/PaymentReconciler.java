package io.github.erikamarrazzo1.boxoffice.payments.application;

import java.time.Clock;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import io.github.erikamarrazzo1.boxoffice.payments.domain.Payment;

@Service
public class PaymentReconciler {

    private static final Logger log = LoggerFactory.getLogger(PaymentReconciler.class);
    private static final int BATCH_SIZE = 50;

    private final PaymentRepository payments;
    private final PaymentProvider provider;
    private final PaymentService service;
    private final Clock clock;

    public PaymentReconciler(PaymentRepository payments, PaymentProvider provider, PaymentService service, Clock clock) {
        this.payments = payments;
        this.provider = provider;
        this.service = service;
        this.clock = clock;
    }

    public void reconcileDuePayments() {
        payments.findDueForCheck(clock.instant(), BATCH_SIZE).forEach(this::reconcile);
    }

    private void reconcile(Payment payment) {
        service.applyProviderStatus(payment.id(), findStatus(payment));
    }

    private ProviderStatus findStatus(Payment payment) {
        try {
            return provider.findStatus(payment.id());
        }
        catch (RuntimeException ex) {
            log.warn("Cannot check payment {}: {}", payment.id(), ex.getMessage());
            return ProviderStatus.PENDING;
        }
    }

}
