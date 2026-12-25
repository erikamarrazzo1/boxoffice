package io.github.erikamarrazzo1.boxoffice.provider;

import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.json.JsonMapper;

@Component
class WebhookSender {

    private static final Logger log = LoggerFactory.getLogger(WebhookSender.class);

    private final TaskScheduler scheduler;
    private final RestClient http;
    private final ProviderProperties properties;
    private final WebhookSigner signer;
    private final JsonMapper json;

    WebhookSender(TaskScheduler scheduler, RestClient.Builder http, ProviderProperties properties, WebhookSigner signer,
            JsonMapper json) {
        this.scheduler = scheduler;
        this.http = http.build();
        this.properties = properties;
        this.signer = signer;
        this.json = json;
    }

    void send(Webhook webhook) {
        deliver(webhook, json.writeValueAsBytes(webhook), 1);
    }

    private void deliver(Webhook webhook, byte[] body, int attempt) {
        try {
            http.post().uri(properties.webhookUrl())
                    .contentType(MediaType.APPLICATION_JSON)
                    .header(WebhookSigner.HEADER, signer.sign(body, Instant.now()))
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();
            log.info("Delivered {} for payment {}", webhook.type(), webhook.reference());
        }
        catch (RestClientException ex) {
            log.warn("Delivery {}/{} of webhook {} failed: {}", attempt, properties.maxAttempts(),
                    webhook.eventId(), ex.getMessage());
            if (attempt < properties.maxAttempts()) {
                scheduler.schedule(() -> deliver(webhook, body, attempt + 1), Instant.now().plus(properties.retryDelay()));
            }
        }
    }

}
