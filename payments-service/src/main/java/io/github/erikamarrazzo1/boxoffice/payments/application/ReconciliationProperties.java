package io.github.erikamarrazzo1.boxoffice.payments.application;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("payments.reconciliation")
public record ReconciliationProperties(
        @DefaultValue("30s") Duration leadBeforeHoldExpiry,
        @DefaultValue("30s") Duration retryInterval) {
}
