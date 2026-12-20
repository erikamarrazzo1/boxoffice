package io.github.erikamarrazzo1.boxoffice.provider;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

/** Accepts payments and decides their outcome. Payments are kept in memory and lost on restart. */
@Component
class PaymentSimulator {

    private final Map<String, UUID> paymentIds = new ConcurrentHashMap<>();
    private final WebhookSender webhooks;

    PaymentSimulator(WebhookSender webhooks) {
        this.webhooks = webhooks;
    }

    /** Repeating a request with the same idempotency key returns the same payment, without a new charge. */
    UUID accept(String idempotencyKey, String reference) {
        return paymentIds.computeIfAbsent(idempotencyKey, key -> {
            UUID paymentId = UUID.randomUUID();
            webhooks.schedule(new Webhook(UUID.randomUUID(), "payment.succeeded", paymentId, reference, Instant.now()));
            return paymentId;
        });
    }

}
