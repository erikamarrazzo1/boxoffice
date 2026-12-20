package io.github.erikamarrazzo1.boxoffice.provider;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.scheduling.TaskScheduler;

import io.github.erikamarrazzo1.boxoffice.provider.SimulatedPayment.Status;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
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
        PaymentSimulator simulator = simulator(1, 0);

        simulator.accept("key", "reference");

        ArgumentCaptor<Webhook> webhook = ArgumentCaptor.forClass(Webhook.class);
        verify(webhooks).send(webhook.capture());
        assertThat(webhook.getValue().type()).isEqualTo("payment.failed");
        assertThat(statusOf(simulator)).isEqualTo(Status.FAILED);
    }

    @Test
    void thePaymentStatusIsKnownEvenIfTheWebhookIsLost() {
        PaymentSimulator simulator = simulator(0, 1);

        simulator.accept("key", "reference");

        verifyNoInteractions(webhooks);
        assertThat(statusOf(simulator)).isEqualTo(Status.SUCCEEDED);
    }

    private PaymentSimulator simulator(double failureRate, double lostWebhookRate) {
        return new PaymentSimulator(webhooks, immediateScheduler, new ProviderProperties(URI.create("http://localhost"),
                Duration.ZERO, Duration.ZERO, 1, failureRate, lostWebhookRate));
    }

    private static Status statusOf(PaymentSimulator simulator) {
        return simulator.findByReference("reference").orElseThrow().status();
    }

}
