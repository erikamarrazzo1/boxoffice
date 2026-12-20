package io.github.erikamarrazzo1.boxoffice.payments.adapter.in.scheduling;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import io.github.erikamarrazzo1.boxoffice.payments.application.PaymentReconciler;

@Component
class ReconciliationJob {

    private final PaymentReconciler reconciler;

    ReconciliationJob(PaymentReconciler reconciler) {
        this.reconciler = reconciler;
    }

    @Scheduled(fixedDelayString = "${payments.reconciliation.poll-interval:1s}")
    void reconcile() {
        reconciler.reconcileDuePayments();
    }

}
