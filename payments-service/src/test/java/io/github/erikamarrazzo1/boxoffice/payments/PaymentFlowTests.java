package io.github.erikamarrazzo1.boxoffice.payments;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.json.JsonMapper;

import io.github.erikamarrazzo1.boxoffice.payments.application.PaymentRepository;
import io.github.erikamarrazzo1.boxoffice.payments.domain.Payment;
import io.github.erikamarrazzo1.boxoffice.payments.domain.PaymentStatus;
import io.github.erikamarrazzo1.boxoffice.events.BookingCreated;
import io.github.erikamarrazzo1.boxoffice.events.IntegrationEvent;
import io.github.erikamarrazzo1.boxoffice.events.Messaging;
import io.github.erikamarrazzo1.boxoffice.events.RefundRequested;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@SpringBootTest(properties = { "payments.reconciliation.retry-interval=200ms", "payments.reconciliation.poll-interval=100ms" })
@AutoConfigureMockMvc
@Import({ TestcontainersConfiguration.class, PaymentFlowTests.RecorderConfiguration.class })
class PaymentFlowTests {

    private static final Duration TIMEOUT = Duration.ofSeconds(20);
    private static final ProviderStub provider = new ProviderStub();

    @Autowired
    private MockMvcTester mvc;
    @Autowired
    private PaymentRepository payments;
    @Autowired
    private KafkaTemplate<String, String> kafka;
    @Autowired
    private JsonMapper json;
    @Autowired
    private JdbcClient jdbc;
    @Value("${payments.webhook.secret}")
    private String webhookSecret;
    @Autowired
    private PaymentEventsRecorder recorder;

    private final UUID bookingId = UUID.randomUUID();

    @DynamicPropertySource
    static void providerUrl(DynamicPropertyRegistry registry) {
        registry.add("payments.provider.base-url", provider::url);
    }

    @BeforeEach
    void resetProvider() {
        provider.reset();
    }

    @AfterAll
    static void stopProvider() {
        provider.server.stop(0);
    }

    @Test
    void aRedeliveredBookingIsChargedOnce() {
        BookingCreated event = bookingCreated();
        send(event);
        send(event);
        awaitEvents("PaymentRequested");

        Payment payment = payment();
        assertThat(payment.status()).isEqualTo(PaymentStatus.REQUESTED);
        assertThat(payment.amount()).isEqualByComparingTo("9.50");
        await().during(Duration.ofSeconds(1)).atMost(TIMEOUT)
                .until(() -> provider.idempotencyKeys.equals(List.of(payment.id().toString())));
    }

    @Test
    void theSameWebhookDeliveredFiveTimesPublishesOneEvent() {
        send(bookingCreated());
        awaitEvents("PaymentRequested");
        UUID webhookEventId = UUID.randomUUID();

        for (int i = 0; i < 5; i++) {
            assertThat(succeeded(webhookEventId, payment().id())).hasStatus(204);
        }

        assertThat(payment().status()).isEqualTo(PaymentStatus.SUCCEEDED);
        await().during(Duration.ofSeconds(2)).atMost(TIMEOUT)
                .until(() -> recorder.types(bookingId).equals(List.of("PaymentRequested", "PaymentSucceeded")));
    }

    @Test
    void failedRequestsAreRetriedWithTheSameIdempotencyKey() {
        provider.failuresLeft.set(2);

        send(bookingCreated());
        awaitEvents("PaymentRequested");

        assertThat(List.copyOf(provider.idempotencyKeys)).hasSize(3).containsOnly(payment().id().toString());
    }

    @Test
    void aWebhookFasterThanTheProviderResponseIsNotOverwritten() {
        provider.beforeResponse = () -> assertThat(succeeded(UUID.randomUUID(), payment().id())).hasStatus(204);

        send(bookingCreated());
        awaitEvents("PaymentSucceeded");

        await().during(Duration.ofSeconds(1)).atMost(TIMEOUT)
                .until(() -> payment().status() == PaymentStatus.SUCCEEDED);
        assertThat(recorder.types(bookingId)).containsExactly("PaymentSucceeded");
    }

    @Test
    void aWebhookRejectedForAnUnknownPaymentIsNotMarkedAsProcessed() {
        UUID webhookEventId = UUID.randomUUID();
        assertThat(succeeded(webhookEventId, UUID.randomUUID())).hasStatus(404);

        send(bookingCreated());
        awaitEvents("PaymentRequested");
        assertThat(succeeded(webhookEventId, payment().id())).hasStatus(204);

        assertThat(payment().status()).isEqualTo(PaymentStatus.SUCCEEDED);
    }

    @Test
    void aFailedPaymentPublishesPaymentFailedOnce() {
        send(bookingCreated());
        awaitEvents("PaymentRequested");

        assertThat(webhook(UUID.randomUUID(), "payment.failed", payment().id())).hasStatus(204);
        assertThat(webhook(UUID.randomUUID(), "payment.failed", payment().id())).hasStatus(204);

        awaitEvents("PaymentRequested", "PaymentFailed");
        assertThat(payment().status()).isEqualTo(PaymentStatus.FAILED);
    }

    @Test
    void aLostWebhookIsRecoveredByAskingTheProvider() {
        send(bookingCreated());
        awaitEvents("PaymentRequested");
        assertThat(payment().nextCheckAt()).isAfter(Instant.now().plusSeconds(500));

        provider.statuses.addAll(List.of("UNAVAILABLE", "PENDING", "SUCCEEDED"));
        makeCheckDue();

        awaitEvents("PaymentRequested", "PaymentSucceeded");
        assertThat(provider.statuses).isEmpty();
        assertThat(payment().nextCheckAt()).isNull();
    }

    @Test
    void aPaymentUnknownToTheProviderFails() {
        send(bookingCreated());
        awaitEvents("PaymentRequested");

        provider.statuses.add("NOT_FOUND");
        makeCheckDue();

        awaitEvents("PaymentRequested", "PaymentFailed");
    }

    @Test
    void webhooksDeliveredOutOfOrderDoNotUndoTheOutcome() {
        send(bookingCreated());
        awaitEvents("PaymentRequested");

        assertThat(succeeded(UUID.randomUUID(), payment().id())).hasStatus(204);
        assertThat(webhook(UUID.randomUUID(), "payment.processing", payment().id())).hasStatus(204);
        assertThat(webhook(UUID.randomUUID(), "payment.failed", payment().id())).hasStatus(204);

        awaitEvents("PaymentRequested", "PaymentSucceeded");
        assertThat(payment().status()).isEqualTo(PaymentStatus.SUCCEEDED);
    }

    @Test
    void aRefundIsRetriedUntilTheProviderAcceptsItAndIsNotRepeated() {
        send(bookingCreated());
        awaitEvents("PaymentRequested");
        assertThat(succeeded(UUID.randomUUID(), payment().id())).hasStatus(204);
        provider.failuresLeft.set(2);
        RefundRequested refund = new RefundRequested(UUID.randomUUID(), Instant.now(), bookingId, payment().id(),
                "ada@example.com", "Metropolis", Instant.now());

        send(refund);
        await().atMost(TIMEOUT).until(() -> payment().status() == PaymentStatus.REFUNDED);
        send(refund);
        assertThat(succeeded(UUID.randomUUID(), payment().id())).hasStatus(204);

        await().during(Duration.ofSeconds(1)).atMost(TIMEOUT).until(() -> provider.refundAttempts.get() == 3);
        assertThat(payment().status()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(recorder.types(bookingId)).containsExactly("PaymentRequested", "PaymentSucceeded");
    }

    @Test
    void webhooksWithoutAValidSignatureAreRejectedAndChangeNothing() {
        send(bookingCreated());
        awaitEvents("PaymentRequested");
        String body = webhookBody(UUID.randomUUID(), "payment.succeeded", payment().id());
        String tampered = body.replace("payment.succeeded", "payment.failed");

        assertThat(postWebhook(body, null)).hasStatus(401);
        assertThat(postWebhook(body, signature(body, "someone-else", Instant.now()))).hasStatus(401);
        assertThat(postWebhook(tampered, signature(body, webhookSecret, Instant.now()))).hasStatus(401);
        assertThat(postWebhook(body, signature(body, webhookSecret, Instant.now().minus(Duration.ofMinutes(6))))).hasStatus(401);
        assertThat(postWebhook(body, "t=abc,v1=xyz")).hasStatus(401);

        assertThat(payment().status()).isEqualTo(PaymentStatus.REQUESTED);
        assertThat(postWebhook(body, signature(body, webhookSecret, Instant.now()))).hasStatus(204);
        assertThat(payment().status()).isEqualTo(PaymentStatus.SUCCEEDED);
    }

    private void makeCheckDue() {
        jdbc.sql("update payments set next_check_at = now() where booking_id = :id").param("id", bookingId).update();
    }

    private BookingCreated bookingCreated() {
        return new BookingCreated(UUID.randomUUID(), Instant.now(), bookingId, new BigDecimal("9.50"), "EUR",
                Instant.now().plusSeconds(600));
    }

    private Payment payment() {
        return payments.findByBooking(bookingId).orElseThrow();
    }

    private void awaitEvents(String... types) {
        await().atMost(TIMEOUT).untilAsserted(() -> assertThat(recorder.types(bookingId)).containsExactly(types));
    }

    private MvcTestResult succeeded(UUID eventId, UUID paymentId) {
        return webhook(eventId, "payment.succeeded", paymentId);
    }

    private MvcTestResult webhook(UUID eventId, String type, UUID paymentId) {
        String body = webhookBody(eventId, type, paymentId);
        return postWebhook(body, signature(body, webhookSecret, Instant.now()));
    }

    private static String webhookBody(UUID eventId, String type, UUID paymentId) {
        return """
                {"eventId": "%s", "type": "%s", "reference": "%s"}
                """.formatted(eventId, type, paymentId);
    }

    private MvcTestResult postWebhook(String body, String signature) {
        var request = mvc.post().uri("/webhooks/payments").contentType(MediaType.APPLICATION_JSON).content(body);
        return signature == null ? request.exchange() : request.header("Boxoffice-Signature", signature).exchange();
    }

    private static String signature(String body, String secret, Instant signedAt) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String timestamp = Long.toString(signedAt.getEpochSecond());
            byte[] digest = mac.doFinal((timestamp + "." + body).getBytes(StandardCharsets.UTF_8));
            return "t=%s,v1=%s".formatted(timestamp, HexFormat.of().formatHex(digest));
        }
        catch (GeneralSecurityException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private void send(IntegrationEvent event) {
        var message = new ProducerRecord<>(Messaging.BOOKING_EVENTS_TOPIC, bookingId.toString(), json.writeValueAsString(event));
        message.headers().add(Messaging.EVENT_TYPE_HEADER, event.getClass().getSimpleName().getBytes(StandardCharsets.UTF_8));
        kafka.send(message).join();
    }

    static class ProviderStub {

        final HttpServer server;
        final List<String> idempotencyKeys = new CopyOnWriteArrayList<>();
        final AtomicInteger failuresLeft = new AtomicInteger();
        final AtomicInteger refundAttempts = new AtomicInteger();
        final Queue<String> statuses = new ConcurrentLinkedQueue<>();
        volatile Runnable beforeResponse = () -> { };

        ProviderStub() {
            try {
                server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            }
            catch (IOException ex) {
                throw new IllegalStateException(ex);
            }
            server.createContext("/api/payments", exchange -> {
                exchange.getRequestBody().readAllBytes();
                if (exchange.getRequestMethod().equals("GET")) {
                    answerStatus(exchange);
                    return;
                }
                idempotencyKeys.add(exchange.getRequestHeaders().getFirst("Idempotency-Key"));
                boolean fail = failuresLeft.getAndUpdate(left -> Math.max(0, left - 1)) > 0;
                if (!fail) {
                    beforeResponse.run();
                }
                exchange.sendResponseHeaders(fail ? 503 : 202, -1);
                exchange.close();
            });
            server.createContext("/api/refunds", exchange -> {
                refundAttempts.incrementAndGet();
                exchange.getRequestBody().readAllBytes();
                boolean fail = failuresLeft.getAndUpdate(left -> Math.max(0, left - 1)) > 0;
                exchange.sendResponseHeaders(fail ? 503 : 200, -1);
                exchange.close();
            });
            server.start();
        }

        private void answerStatus(HttpExchange exchange) throws IOException {
            String status = statuses.remove();
            switch (status) {
                case "NOT_FOUND" -> exchange.sendResponseHeaders(404, -1);
                case "UNAVAILABLE" -> exchange.sendResponseHeaders(503, -1);
                default -> {
                    byte[] body = "{\"status\": \"%s\"}".formatted(status).getBytes(StandardCharsets.UTF_8);
                    exchange.getResponseHeaders().add("Content-Type", "application/json");
                    exchange.sendResponseHeaders(200, body.length);
                    exchange.getResponseBody().write(body);
                }
            }
            exchange.close();
        }

        String url() {
            return "http://localhost:" + server.getAddress().getPort();
        }

        void reset() {
            idempotencyKeys.clear();
            failuresLeft.set(0);
            statuses.clear();
            refundAttempts.set(0);
            beforeResponse = () -> { };
        }

    }

    @TestConfiguration(proxyBeanMethods = false)
    static class RecorderConfiguration {

        @Bean
        PaymentEventsRecorder paymentEventsRecorder() {
            return new PaymentEventsRecorder();
        }

    }

    static class PaymentEventsRecorder {

        private final Queue<ConsumerRecord<String, String>> received = new ConcurrentLinkedQueue<>();

        @KafkaListener(topics = Messaging.PAYMENT_EVENTS_TOPIC, groupId = "test-recorder")
        void on(ConsumerRecord<String, String> message) {
            received.add(message);
        }

        List<String> types(UUID bookingId) {
            return received.stream().filter(message -> message.key().equals(bookingId.toString()))
                    .map(message -> new String(message.headers().lastHeader(Messaging.EVENT_TYPE_HEADER).value(), StandardCharsets.UTF_8))
                    .toList();
        }

    }

}
