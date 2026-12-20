package io.github.erikamarrazzo1.boxoffice.payments.application;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.erikamarrazzo1.boxoffice.payments.domain.Payment;
import io.github.erikamarrazzo1.boxoffice.payments.domain.PaymentStatus;
import io.github.erikamarrazzo1.boxoffice.events.PaymentRequested;
import io.github.erikamarrazzo1.boxoffice.events.PaymentSucceeded;

@Service
public class PaymentService {

    private final PaymentRepository payments;
    private final ProcessedWebhooks processedWebhooks;
    private final PaymentProvider provider;
    private final EventPublisher events;
    private final TransactionTemplate transaction;
    private final Clock clock;

    public PaymentService(PaymentRepository payments, ProcessedWebhooks processedWebhooks, PaymentProvider provider,
            EventPublisher events, TransactionTemplate transaction, Clock clock) {
        this.payments = payments;
        this.processedWebhooks = processedWebhooks;
        this.provider = provider;
        this.events = events;
        this.transaction = transaction;
        this.clock = clock;
    }

    /**
     * Requests the payment of a booking. Can be repeated after a failure at any point: the payment is stored
     * before calling the provider, so every attempt uses the same id. The provider is called outside the
     * transactions, to avoid holding a database connection during a remote call.
     */
    public void requestPayment(UUID bookingId, BigDecimal amount, String currency) {
        Payment payment = transaction.execute(status -> findOrCreate(bookingId, amount, currency));
        if (payment.status() != PaymentStatus.PENDING) {
            return;
        }
        provider.request(payment);
        transaction.executeWithoutResult(status -> markRequested(payment.id()));
    }

    @Transactional
    public void paymentSucceeded(UUID webhookEventId, UUID paymentId) {
        if (!processedWebhooks.markProcessed(webhookEventId)) {
            return;
        }
        Payment payment = findForUpdate(paymentId);
        if (payment.succeed()) {
            payments.update(payment);
            events.publish(new PaymentSucceeded(UUID.randomUUID(), clock.instant(), payment.bookingId(), payment.id()));
        }
    }

    private Payment findOrCreate(UUID bookingId, BigDecimal amount, String currency) {
        return payments.findByBooking(bookingId).orElseGet(() -> {
            Payment payment = Payment.create(bookingId, amount, currency, clock.instant());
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
