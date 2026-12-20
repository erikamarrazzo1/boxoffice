package io.github.erikamarrazzo1.boxoffice.provider;

import java.net.URI;
import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * @param webhookUrl where the outcome of each payment is sent
 * @param webhookDelay time between accepting a payment and the first webhook delivery
 * @param retryDelay time between delivery attempts when the receiver does not answer with 2xx
 * @param maxAttempts deliveries attempted before giving up
 */
@ConfigurationProperties("provider")
record ProviderProperties(
        URI webhookUrl,
        @DefaultValue("1s") Duration webhookDelay,
        @DefaultValue("2s") Duration retryDelay,
        @DefaultValue("5") int maxAttempts) {
}
