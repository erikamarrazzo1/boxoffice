package io.github.erikamarrazzo1.boxoffice.provider;

import java.net.URI;
import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("provider")
record ProviderProperties(
        URI webhookUrl,
        @DefaultValue("1s") Duration webhookDelay,
        @DefaultValue("2s") Duration retryDelay,
        @DefaultValue("5") int maxAttempts,
        @DefaultValue("0") double failureRate,
        @DefaultValue("0") double lostWebhookRate) {
}
