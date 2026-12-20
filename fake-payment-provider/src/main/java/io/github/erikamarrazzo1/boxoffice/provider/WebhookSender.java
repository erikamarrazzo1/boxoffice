package io.github.erikamarrazzo1.boxoffice.provider;

import java.time.Duration;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Delivers webhooks in the background, repeating them until the receiver answers with 2xx. */
@Component
class WebhookSender {

    private static final Logger log = LoggerFactory.getLogger(WebhookSender.class);

    private final TaskScheduler scheduler;
    private final RestClient http;
    private final ProviderProperties properties;

    WebhookSender(TaskScheduler scheduler, RestClient.Builder http, ProviderProperties properties) {
        this.scheduler = scheduler;
        this.http = http.build();
        this.properties = properties;
    }

    void schedule(Webhook webhook) {
        schedule(webhook, 1, properties.webhookDelay());
    }

    private void schedule(Webhook webhook, int attempt, Duration delay) {
        scheduler.schedule(() -> deliver(webhook, attempt), Instant.now().plus(delay));
    }

    private void deliver(Webhook webhook, int attempt) {
        try {
            http.post().uri(properties.webhookUrl())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(webhook)
                    .retrieve()
                    .toBodilessEntity();
            log.info("Delivered {} for payment {}", webhook.type(), webhook.reference());
        }
        catch (RestClientException ex) {
            log.warn("Delivery {}/{} of webhook {} failed: {}", attempt, properties.maxAttempts(),
                    webhook.eventId(), ex.getMessage());
            if (attempt < properties.maxAttempts()) {
                schedule(webhook, attempt + 1, properties.retryDelay());
            }
        }
    }

}
