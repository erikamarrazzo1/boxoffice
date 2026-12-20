package io.github.erikamarrazzo1.boxoffice.provider;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

@Component
class PaymentSimulator {

    private final Map<String, UUID> paymentIds = new ConcurrentHashMap<>();
    private final WebhookSender webhooks;

    PaymentSimulator(WebhookSender webhooks) {
        this.webhooks = webhooks;
    }

    UUID accept(String idempotencyKey, String reference) {
        return paymentIds.computeIfAbsent(idempotencyKey, key -> {
            UUID paymentId = UUID.randomUUID();
            webhooks.schedule(new Webhook(UUID.randomUUID(), "payment.succeeded", paymentId, reference, Instant.now()));
            return paymentId;
        });
    }

}
