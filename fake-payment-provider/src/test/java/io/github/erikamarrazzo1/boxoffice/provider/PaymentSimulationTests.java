package io.github.erikamarrazzo1.boxoffice.provider;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@SpringBootTest(properties = { "provider.webhook-delay=50ms", "provider.retry-delay=50ms", "provider.max-attempts=3" })
@AutoConfigureMockMvc
class PaymentSimulationTests {

    private static final List<String> deliveries = new CopyOnWriteArrayList<>();
    private static final List<String> signatures = new CopyOnWriteArrayList<>();
    private static final AtomicInteger failuresLeft = new AtomicInteger();
    private static HttpServer receiver;

    @Autowired
    private MockMvcTester mvc;
    @Autowired
    private JsonMapper json;
    @Autowired
    private WebhookSigner signer;

    @BeforeAll
    static void startReceiver() throws IOException {
        receiver = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        receiver.createContext("/webhooks", exchange -> {
            byte[] body = exchange.getRequestBody().readAllBytes();
            deliveries.add(new String(body));
            signatures.add(exchange.getRequestHeaders().getFirst("Boxoffice-Signature") + " " + new String(body));
            boolean fail = failuresLeft.getAndUpdate(left -> Math.max(0, left - 1)) > 0;
            exchange.sendResponseHeaders(fail ? 500 : 204, -1);
            exchange.close();
        });
        receiver.start();
    }

    @AfterAll
    static void stopReceiver() {
        receiver.stop(0);
    }

    @DynamicPropertySource
    static void webhookUrl(DynamicPropertyRegistry registry) {
        registry.add("provider.webhook-url", () -> "http://localhost:%d/webhooks".formatted(receiver.getAddress().getPort()));
    }

    @BeforeEach
    void reset() {
        deliveries.clear();
        signatures.clear();
        failuresLeft.set(0);
    }

    @Test
    void repeatedRequestsCreateOnePayment() {
        String reference = UUID.randomUUID().toString();

        MvcTestResult first = pay(reference);
        MvcTestResult second = pay(reference);

        assertThat(first).hasStatus(202);
        assertThat(second).hasStatus(202);
        assertThat(paymentId(first)).isEqualTo(paymentId(second));
        awaitDeliveries(2);
        Webhook webhook = json.readValue(deliveries.get(1), Webhook.class);
        assertThat(webhook.type()).isEqualTo("payment.succeeded");
        assertThat(webhook.reference()).isEqualTo(reference);
    }

    @Test
    void webhooksAreSignedWithTheSharedSecret() {
        pay(UUID.randomUUID().toString());
        awaitDeliveries(2);

        for (String delivery : signatures) {
            String header = delivery.substring(0, delivery.indexOf(' '));
            String body = delivery.substring(delivery.indexOf(' ') + 1);
            Instant signedAt = Instant.ofEpochSecond(Long.parseLong(header.substring(2, header.indexOf(','))));
            assertThat(header).isEqualTo(signer.sign(body.getBytes(StandardCharsets.UTF_8), signedAt));
            assertThat(signedAt).isBetween(Instant.now().minusSeconds(10), Instant.now());
        }
        assertThat(signer.sign("{}".getBytes(StandardCharsets.UTF_8), Instant.ofEpochSecond(1)))
                .isNotEqualTo(new WebhookSigner(new ProviderProperties(null, "other-secret", null, null, 0, 0, 0, 0, 0, 0, null))
                        .sign("{}".getBytes(StandardCharsets.UTF_8), Instant.ofEpochSecond(1)));
    }

    @Test
    void aFailedDeliveryIsRepeatedWithTheSameEvent() {
        failuresLeft.set(1);

        pay(UUID.randomUUID().toString());

        awaitDeliveries(3);
        assertThat(deliveries).filteredOn(deliveries.get(0)::equals).hasSize(2);
    }

    @Test
    void deliveryStopsAfterTheMaximumNumberOfAttempts() {
        failuresLeft.set(100);

        pay(UUID.randomUUID().toString());

        awaitDeliveries(6);
    }

    private static void awaitDeliveries(int count) {
        await().during(Duration.ofMillis(500)).atMost(Duration.ofSeconds(5)).until(() -> deliveries.size() == count);
    }

    private MvcTestResult pay(String reference) {
        return mvc.post().uri("/api/payments").header("Idempotency-Key", reference)
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"reference": "%s", "amount": 9.50, "currency": "EUR"}
                        """.formatted(reference)).exchange();
    }

    private UUID paymentId(MvcTestResult response) {
        return json.readValue(response.getResponse().getContentAsByteArray(), PaymentController.PaymentResponse.class).id();
    }

}
