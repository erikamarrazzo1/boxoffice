package io.github.erikamarrazzo1.boxoffice.provider;

import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Component;

import io.github.erikamarrazzo1.boxoffice.provider.SimulatedPayment.Status;

@Component
class PaymentSimulator {

    private static final Logger log = LoggerFactory.getLogger(PaymentSimulator.class);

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
        scheduler.schedule(() -> settle(idempotencyKey), Instant.now().plus(properties.webhookDelay()));
        return payment;
    }

    Optional<SimulatedPayment> findByReference(String reference) {
        return payments.values().stream().filter(payment -> payment.reference().equals(reference)).findFirst();
    }

    private void settle(String idempotencyKey) {
        Status outcome = happens(properties.failureRate()) ? Status.FAILED : Status.SUCCEEDED;
        SimulatedPayment payment = payments.computeIfPresent(idempotencyKey, (key, pending) -> pending.with(outcome));
        if (happens(properties.lostWebhookRate())) {
            log.info("Losing the webhook of payment {} ({})", payment.reference(), outcome);
            return;
        }
        webhooks.send(new Webhook(UUID.randomUUID(), "payment." + outcome.name().toLowerCase(Locale.ROOT), payment.id(),
                payment.reference(), Instant.now()));
    }

    private static boolean happens(double rate) {
        return ThreadLocalRandom.current().nextDouble() < rate;
    }

}
