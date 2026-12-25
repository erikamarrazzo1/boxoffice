package io.github.erikamarrazzo1.boxoffice.provider;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.scheduling.TaskScheduler;

import io.github.erikamarrazzo1.boxoffice.provider.SimulatedPayment.Status;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class PaymentSimulatorTests {

    private final WebhookSender webhooks = mock(WebhookSender.class);
    private final TaskScheduler immediateScheduler = mock(TaskScheduler.class);

    @BeforeEach
    void runTasksImmediately() {
        when(immediateScheduler.schedule(any(Runnable.class), any(Instant.class))).thenAnswer(call -> {
            call.getArgument(0, Runnable.class).run();
            return null;
        });
    }

    @Test
    void aFailedPaymentIsNotified() {
        PaymentSimulator simulator = simulator(1, 0, 0, 0);

        simulator.accept("key", "reference");

        assertThat(sentWebhooks()).extracting(Webhook::type).containsExactly("payment.processing", "payment.failed");
        assertThat(statusOf(simulator)).isEqualTo(Status.FAILED);
    }

    @Test
    void thePaymentStatusIsKnownEvenIfTheWebhookIsLost() {
        PaymentSimulator simulator = simulator(0, 1, 0, 0);

        simulator.accept("key", "reference");

        verifyNoInteractions(webhooks);
        assertThat(statusOf(simulator)).isEqualTo(Status.SUCCEEDED);
    }

    @Test
    void duplicatedWebhooksCarryTheSameEventId() {
        simulator(0, 0, 1, 0).accept("key", "reference");

        assertThat(sentWebhooks()).hasSize(10);
        assertThat(sentWebhooks().stream().map(Webhook::eventId).distinct()).hasSize(2);
    }

    @Test
    void theOutcomeCanArriveBeforeThePreviousEvent() {
        simulator(0, 0, 0, 1).accept("key", "reference");

        assertThat(sentWebhooks()).extracting(Webhook::type).containsExactly("payment.succeeded", "payment.processing");
    }

    @Test
    void refundingTwiceHasTheSameResult() {
        PaymentSimulator simulator = simulator(0, 0, 0, 0);
        simulator.accept("key", "reference");

        assertThat(simulator.refund("reference")).isEqualTo(simulator.refund("reference"));
        assertThat(statusOf(simulator)).isEqualTo(Status.REFUNDED);
    }

    private List<Webhook> sentWebhooks() {
        ArgumentCaptor<Webhook> webhook = ArgumentCaptor.forClass(Webhook.class);
        verify(webhooks, atLeastOnce()).send(webhook.capture());
        return webhook.getAllValues();
    }

    private PaymentSimulator simulator(double failureRate, double lostWebhookRate, double duplicateRate,
            double outOfOrderRate) {
        return new PaymentSimulator(webhooks, immediateScheduler, new ProviderProperties(URI.create("http://localhost"), "secret",
                Duration.ZERO, Duration.ZERO, 1, failureRate, lostWebhookRate, duplicateRate, outOfOrderRate, 0, Duration.ZERO));
    }

    private static Status statusOf(PaymentSimulator simulator) {
        return simulator.findByReference("reference").orElseThrow().status();
    }

}
