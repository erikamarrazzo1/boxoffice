package io.github.erikamarrazzo1.boxoffice.payments.application;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.erikamarrazzo1.boxoffice.payments.domain.Payment;
import io.github.erikamarrazzo1.boxoffice.payments.domain.PaymentStatus;
import io.github.erikamarrazzo1.boxoffice.events.PaymentFailed;
import io.github.erikamarrazzo1.boxoffice.events.PaymentRequested;
import io.github.erikamarrazzo1.boxoffice.events.PaymentSucceeded;

@Service
public class PaymentService {

    private final PaymentRepository payments;
    private final ProcessedWebhooks processedWebhooks;
    private final PaymentProvider provider;
    private final EventPublisher events;
    private final TransactionTemplate transaction;
    private final ReconciliationProperties reconciliation;
    private final Clock clock;

    public PaymentService(PaymentRepository payments, ProcessedWebhooks processedWebhooks, PaymentProvider provider,
            EventPublisher events, TransactionTemplate transaction, ReconciliationProperties reconciliation,
            Clock clock) {
        this.payments = payments;
        this.processedWebhooks = processedWebhooks;
        this.provider = provider;
        this.events = events;
        this.transaction = transaction;
        this.reconciliation = reconciliation;
        this.clock = clock;
    }

    public void requestPayment(UUID bookingId, BigDecimal amount, String currency, Instant holdExpiresAt) {
        Payment payment = transaction.execute(status -> findOrCreate(bookingId, amount, currency, holdExpiresAt));
        if (payment.status() != PaymentStatus.PENDING) {
            return;
        }
        provider.request(payment);
        transaction.executeWithoutResult(status -> markRequested(payment.id()));
    }

    @Transactional
    public void paymentSucceeded(UUID webhookEventId, UUID paymentId) {
        if (processedWebhooks.markProcessed(webhookEventId)) {
            succeed(findForUpdate(paymentId));
        }
    }

    @Transactional
    public void paymentFailed(UUID webhookEventId, UUID paymentId) {
        if (processedWebhooks.markProcessed(webhookEventId)) {
            fail(findForUpdate(paymentId));
        }
    }

    @Transactional
    public void applyProviderStatus(UUID paymentId, ProviderStatus providerStatus) {
        Payment payment = findForUpdate(paymentId);
        switch (providerStatus) {
            case SUCCEEDED -> succeed(payment);
            case FAILED, NOT_FOUND -> fail(payment);
            case PENDING -> checkAgainLater(payment);
        }
    }

    @Transactional
    public void paymentProcessing(UUID webhookEventId, UUID paymentId) {
        if (processedWebhooks.markProcessed(webhookEventId)) {
            markRequested(paymentId);
        }
    }

    @Transactional
    public void requestRefund(UUID paymentId) {
        Payment payment = findForUpdate(paymentId);
        if (payment.requestRefund(clock.instant())) {
            payments.update(payment);
        }
    }

    @Transactional
    public void markRefunded(UUID paymentId) {
        Payment payment = findForUpdate(paymentId);
        if (payment.markRefunded()) {
            payments.update(payment);
        }
    }

    @Transactional
    public void checkAgainLater(UUID paymentId) {
        checkAgainLater(findForUpdate(paymentId));
    }

    private void succeed(Payment payment) {
        if (payment.succeed()) {
            payments.update(payment);
            events.publish(new PaymentSucceeded(UUID.randomUUID(), clock.instant(), payment.bookingId(), payment.id()));
        }
    }

    private void fail(Payment payment) {
        if (payment.fail()) {
            payments.update(payment);
            events.publish(new PaymentFailed(UUID.randomUUID(), clock.instant(), payment.bookingId(), payment.id()));
        }
    }

    private void checkAgainLater(Payment payment) {
        if (payment.checkAgainAt(clock.instant().plus(reconciliation.retryInterval()))) {
            payments.update(payment);
        }
    }

    private Instant firstCheckAt(Instant holdExpiresAt) {
        Instant beforeExpiry = holdExpiresAt.minus(reconciliation.leadBeforeHoldExpiry());
        Instant earliest = clock.instant().plus(reconciliation.leadBeforeHoldExpiry());
        return beforeExpiry.isAfter(earliest) ? beforeExpiry : earliest;
    }

    private Payment findOrCreate(UUID bookingId, BigDecimal amount, String currency, Instant holdExpiresAt) {
        return payments.findByBooking(bookingId).orElseGet(() -> {
            Payment payment = Payment.create(bookingId, amount, currency, clock.instant(),
                    firstCheckAt(holdExpiresAt));
            payments.add(payment);
            return payment;
        });
    }

    private void markRequested(UUID paymentId) {
        Payment payment = findForUpdate(paymentId);
        if (payment.markRequested()) {
            payments.update(payment);
            events.publish(new PaymentRequested(UUID.randomUUID(), clock.instant(), payment.bookingId(), payment.id()));
        }
    }

    private Payment findForUpdate(UUID paymentId) {
        return payments.findForUpdate(paymentId).orElseThrow(() -> new PaymentNotFoundException(paymentId));
    }

}
