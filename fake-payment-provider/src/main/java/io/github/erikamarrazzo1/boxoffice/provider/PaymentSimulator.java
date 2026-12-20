package io.github.erikamarrazzo1.boxoffice.provider;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import io.github.erikamarrazzo1.boxoffice.provider.SimulatedPayment.Status;

@Component
class PaymentSimulator {

    private static final Logger log = LoggerFactory.getLogger(PaymentSimulator.class);

    private static final int DUPLICATED_COPIES = 5;

    private final Map<String, SimulatedPayment> payments = new ConcurrentHashMap<>();
    private final WebhookSender webhooks;
    private final TaskScheduler scheduler;
    private final ProviderProperties properties;

    PaymentSimulator(WebhookSender webhooks, TaskScheduler scheduler, ProviderProperties properties) {
        this.webhooks = webhooks;
        this.scheduler = scheduler;
        this.properties = properties;
    }

    SimulatedPayment accept(String idempotencyKey, String reference) {
        SimulatedPayment payment = new SimulatedPayment(UUID.randomUUID(), reference, Status.PENDING);
        SimulatedPayment existing = payments.putIfAbsent(idempotencyKey, payment);
        if (existing != null) {
            return existing;
        }
        Duration delay = happens(properties.slowPaymentRate()) ? properties.slowPaymentDelay() : properties.webhookDelay();
        scheduler.schedule(() -> settle(idempotencyKey), Instant.now().plus(delay));
        return payment;
    }

    Optional<SimulatedPayment> findByReference(String reference) {
        return payments.values().stream().filter(payment -> payment.reference().equals(reference)).findFirst();
    }

    SimulatedPayment refund(String reference) {
        String key = payments.entrySet().stream().filter(entry -> entry.getValue().reference().equals(reference))
                .map(Map.Entry::getKey).findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return payments.computeIfPresent(key, (unused, payment) -> {
            if (payment.status() != Status.SUCCEEDED && payment.status() != Status.REFUNDED) {
                throw new ResponseStatusException(HttpStatus.CONFLICT);
            }
            return payment.with(Status.REFUNDED);
        });
    }

    private void settle(String idempotencyKey) {
        Status outcome = happens(properties.failureRate()) ? Status.FAILED : Status.SUCCEEDED;
        SimulatedPayment payment = payments.computeIfPresent(idempotencyKey, (key, pending) -> pending.with(outcome));
        if (happens(properties.lostWebhookRate())) {
            log.info("Losing the webhooks of payment {} ({})", payment.reference(), outcome);
            return;
        }
        Webhook processing = webhook(payment, "payment.processing");
        Webhook result = webhook(payment, "payment." + outcome.name().toLowerCase(Locale.ROOT));
        if (happens(properties.outOfOrderWebhookRate())) {
            send(result);
            send(processing);
        }
        else {
            send(processing);
            send(result);
        }
    }

    private void send(Webhook webhook) {
        int copies = happens(properties.duplicateWebhookRate()) ? DUPLICATED_COPIES : 1;
        for (int i = 0; i < copies; i++) {
            webhooks.send(webhook);
        }
    }

    private static Webhook webhook(SimulatedPayment payment, String type) {
        return new Webhook(UUID.randomUUID(), type, payment.id(), payment.reference(), Instant.now());
    }

    private static boolean happens(double rate) {
        return ThreadLocalRandom.current().nextDouble() < rate;
    }

}
