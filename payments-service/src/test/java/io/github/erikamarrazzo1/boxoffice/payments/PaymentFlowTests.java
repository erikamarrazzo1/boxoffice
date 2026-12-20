package io.github.erikamarrazzo1.boxoffice.payments;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import com.sun.net.httpserver.HttpServer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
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
import io.github.erikamarrazzo1.boxoffice.events.Messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@SpringBootTest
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
        return mvc.post().uri("/webhooks/payments").contentType(MediaType.APPLICATION_JSON).content("""
                {"eventId": "%s", "type": "payment.succeeded", "reference": "%s"}
                """.formatted(eventId, paymentId)).exchange();
    }

    private void send(BookingCreated event) {
        var message = new ProducerRecord<>(Messaging.BOOKING_EVENTS_TOPIC, bookingId.toString(), json.writeValueAsString(event));
        message.headers().add(Messaging.EVENT_TYPE_HEADER, "BookingCreated".getBytes(StandardCharsets.UTF_8));
        kafka.send(message).join();
    }

    /** A real HTTP server, so that the tests also cover the client. */
    static class ProviderStub {

        final HttpServer server;
        final List<String> idempotencyKeys = new CopyOnWriteArrayList<>();
        final AtomicInteger failuresLeft = new AtomicInteger();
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
                idempotencyKeys.add(exchange.getRequestHeaders().getFirst("Idempotency-Key"));
                boolean fail = failuresLeft.getAndUpdate(left -> Math.max(0, left - 1)) > 0;
                if (!fail) {
                    beforeResponse.run();
                }
                exchange.sendResponseHeaders(fail ? 503 : 202, -1);
                exchange.close();
            });
            server.start();
        }

        String url() {
            return "http://localhost:" + server.getAddress().getPort();
        }

        void reset() {
            idempotencyKeys.clear();
            failuresLeft.set(0);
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
