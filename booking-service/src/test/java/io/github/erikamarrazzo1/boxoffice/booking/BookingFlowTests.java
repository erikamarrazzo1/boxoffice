package io.github.erikamarrazzo1.boxoffice.booking;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Currency;
import java.util.List;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.json.JsonMapper;

import io.github.erikamarrazzo1.boxoffice.booking.application.AccountService;
import io.github.erikamarrazzo1.boxoffice.booking.application.BookingService;
import io.github.erikamarrazzo1.boxoffice.booking.application.Requester;
import io.github.erikamarrazzo1.boxoffice.booking.application.ScreeningService;
import io.github.erikamarrazzo1.boxoffice.booking.domain.Account;
import io.github.erikamarrazzo1.boxoffice.booking.domain.Booking;
import io.github.erikamarrazzo1.boxoffice.booking.domain.BookingStatus;
import io.github.erikamarrazzo1.boxoffice.booking.domain.Customer;
import io.github.erikamarrazzo1.boxoffice.booking.domain.Money;
import io.github.erikamarrazzo1.boxoffice.booking.domain.Screening;
import io.github.erikamarrazzo1.boxoffice.events.BookingCancelled;
import io.github.erikamarrazzo1.boxoffice.events.BookingConfirmed;
import io.github.erikamarrazzo1.boxoffice.events.BookingCreated;
import io.github.erikamarrazzo1.boxoffice.events.BookingExpired;
import io.github.erikamarrazzo1.boxoffice.events.IntegrationEvent;
import io.github.erikamarrazzo1.boxoffice.events.Messaging;
import io.github.erikamarrazzo1.boxoffice.events.PaymentFailed;
import io.github.erikamarrazzo1.boxoffice.events.PaymentSucceeded;
import io.github.erikamarrazzo1.boxoffice.events.RefundRequested;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@SpringBootTest
@AutoConfigureMockMvc
@Import({ TestcontainersConfiguration.class, BookingFlowTests.RecorderConfiguration.class })
class BookingFlowTests {

    private static final Duration TIMEOUT = Duration.ofSeconds(20);
    private static final String PASSWORD = "password-123";
    private static final Requester ADMIN = new Requester(UUID.randomUUID(), true);

    @Autowired
    private MockMvcTester mvc;
    @Autowired
    private ScreeningService screenings;
    @Autowired
    private BookingService bookings;
    @Autowired
    private AccountService accounts;
    @Autowired
    private StringRedisTemplate redis;
    @Autowired
    private KafkaTemplate<String, String> kafka;
    @Autowired
    private JsonMapper json;
    @Autowired
    private JdbcClient jdbc;
    @Autowired
    private BookingEventsRecorder recorder;

    private Screening screening;
    private Customer ada;
    private Customer bob;
    private String adaToken;
    private UUID seatId;

    @BeforeEach
    void registerCustomers() {
        ada = customer();
        bob = customer();
        adaToken = accounts.login(ada.email(), PASSWORD).value();
    }

    @BeforeEach
    void scheduleScreening() {
        screening = screenings.schedule("Metropolis", "Room 1", Instant.now().plus(Duration.ofDays(1)),
                new Money(new BigDecimal("9.50"), Currency.getInstance("EUR")), 1, 2);
        seatId = screenings.seats(screening.id()).get(0).seat().id();
    }

    @Test
    void bookingASeatHoldsItAndPublishesBookingCreated() {
        MvcTestResult response = book(seatId);

        assertThat(response).hasStatus(201).bodyJson().extractingPath("$.status").isEqualTo("PENDING");
        UUID bookingId = bookingId(response);
        assertThat(redis.opsForValue().get(holdKey())).isEqualTo(bookingId.toString());
        assertThat(redis.getExpire(holdKey())).isBetween(1L, 600L);
        assertThat(screenings.seats(screening.id())).extracting("available").containsExactly(false, true);

        await().atMost(TIMEOUT).until(() -> recorder.count(bookingId, BookingCreated.class) == 1);
        BookingCreated event = recorder.first(bookingId, BookingCreated.class, json);
        assertThat(event.amount()).isEqualByComparingTo("9.50");
        assertThat(event.currency()).isEqualTo("EUR");
    }

    @Test
    void concurrentRequestsForTheSameSeatProduceOneBooking() throws Exception {
        int requests = 20;
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(requests);
        try {
            List<Future<Integer>> statuses = new ArrayList<>();
            for (int i = 0; i < requests; i++) {
                statuses.add(executor.submit(() -> {
                    start.await();
                    return book(seatId).getResponse().getStatus();
                }));
            }
            start.countDown();

            List<Integer> results = new ArrayList<>();
            for (Future<Integer> status : statuses) {
                results.add(status.get());
            }
            assertThat(results).containsOnlyOnce(201);
            assertThat(results).filteredOn(status -> status == 409).hasSize(requests - 1);
        }
        finally {
            executor.shutdownNow();
        }
    }

    @Test
    void theDatabasePreventsDoubleBookingEvenIfTheHoldIsLost() {
        assertThat(book(seatId)).hasStatus(201);
        redis.delete(holdKey());

        assertThat(book(seatId)).hasStatus(409);
        assertThat(redis.hasKey(holdKey())).as("hold of the rejected request is released").isFalse();
    }

    @Test
    void repeatedPaymentEventsConfirmTheBookingOnce() {
        Booking booking = bookings.create(seatId, ada);
        PaymentSucceeded payment = new PaymentSucceeded(UUID.randomUUID(), Instant.now(), booking.id(), UUID.randomUUID());

        for (int i = 0; i < 5; i++) {
            send(payment);
        }
        // Same key, same partition: once this booking is confirmed, the five events above were consumed.
        Booking marker = bookings.create(otherSeatId(), bob);
        send(new PaymentSucceeded(UUID.randomUUID(), Instant.now(), marker.id(), UUID.randomUUID()), booking.id());

        await().atMost(TIMEOUT).until(() -> recorder.count(marker.id(), BookingConfirmed.class) == 1);
        assertThat(bookings.get(booking.id(), ADMIN).status()).isEqualTo(BookingStatus.CONFIRMED);
        // The two bookings may be on different partitions of booking-events: leave time for a duplicate to show up.
        await().during(Duration.ofSeconds(2)).atMost(TIMEOUT)
                .until(() -> recorder.count(booking.id(), BookingConfirmed.class) == 1);
        BookingConfirmed event = recorder.first(booking.id(), BookingConfirmed.class, json);
        assertThat(event.movie()).isEqualTo("Metropolis");
        assertThat(event.customerEmail()).isEqualTo(ada.email());
    }

    @Test
    void aFailedPaymentCancelsTheBookingAndFreesTheSeat() {
        Booking booking = bookings.create(seatId, ada);

        send(new PaymentFailed(UUID.randomUUID(), Instant.now(), booking.id(), UUID.randomUUID()), booking.id());

        await().atMost(TIMEOUT).until(() -> recorder.count(booking.id(), BookingCancelled.class) == 1);
        assertThat(bookings.get(booking.id(), ADMIN).status()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(book(seatId)).hasStatus(201);
    }

    @Test
    void anUnpaidBookingExpiresAndFreesTheSeat() {
        Booking booking = bookings.create(seatId, ada);
        Booking notYetExpired = bookings.create(otherSeatId(), bob);

        jdbc.sql("update bookings set hold_expires_at = now() where id = :id").param("id", booking.id()).update();

        await().atMost(TIMEOUT).until(() -> recorder.count(booking.id(), BookingExpired.class) == 1);
        assertThat(bookings.get(booking.id(), ADMIN).status()).isEqualTo(BookingStatus.EXPIRED);
        assertThat(bookings.get(notYetExpired.id(), ADMIN).status()).isEqualTo(BookingStatus.PENDING);
        assertThat(book(seatId)).hasStatus(201);
    }

    @Test
    void aPaymentArrivingAfterExpiryIsRefundedOnceAndNeverConfirmsTheBooking() {
        Booking expired = bookings.create(seatId, ada);
        bookings.expire(expired.id());
        Booking newOwner = bookings.create(seatId, bob);
        PaymentSucceeded latePayment = new PaymentSucceeded(UUID.randomUUID(), Instant.now(), expired.id(), UUID.randomUUID());

        for (int i = 0; i < 5; i++) {
            send(latePayment);
        }

        await().during(Duration.ofSeconds(2)).atMost(TIMEOUT)
                .until(() -> recorder.count(expired.id(), RefundRequested.class) == 1);
        assertThat(recorder.first(expired.id(), RefundRequested.class, json).paymentId()).isEqualTo(latePayment.paymentId());
        assertThat(recorder.count(expired.id(), BookingConfirmed.class)).isZero();
        assertThat(bookings.get(expired.id(), ADMIN).status()).isEqualTo(BookingStatus.EXPIRED);
        assertThat(bookings.get(newOwner.id(), ADMIN).status()).isEqualTo(BookingStatus.PENDING);
        assertThat(jdbc.sql("select booking_status from late_payments where payment_id = :id")
                .param("id", latePayment.paymentId()).query(String.class).list()).containsExactly("EXPIRED");
    }

    @Test
    void rejectsInvalidRequests() {
        assertThat(book(UUID.randomUUID())).hasStatus(404);
        assertThat(mvc.post().uri("/api/bookings").contentType(MediaType.APPLICATION_JSON)
                .header("Authorization", "Bearer " + adaToken).content("{}")).hasStatus(400);
    }

    private MvcTestResult book(UUID seat) {
        return mvc.post().uri("/api/bookings").contentType(MediaType.APPLICATION_JSON)
                .header("Authorization", "Bearer " + adaToken).content("{\"seatId\":\"%s\"}".formatted(seat)).exchange();
    }

    private Customer customer() {
        Account account = accounts.register(UUID.randomUUID() + "@example.com", PASSWORD);
        return new Customer(account.id(), account.email());
    }

    private UUID bookingId(MvcTestResult response) {
        String location = response.getResponse().getHeader("Location");
        return UUID.fromString(location.substring(location.lastIndexOf('/') + 1));
    }

    private UUID otherSeatId() {
        return screenings.seats(screening.id()).get(1).seat().id();
    }

    private String holdKey() {
        return "seat-hold:" + seatId;
    }

    private void send(PaymentSucceeded event) {
        send(event, event.bookingId());
    }

    private void send(IntegrationEvent event, UUID key) {
        var message = new ProducerRecord<>(Messaging.PAYMENT_EVENTS_TOPIC, key.toString(), json.writeValueAsString(event));
        message.headers().add(Messaging.EVENT_TYPE_HEADER, event.getClass().getSimpleName().getBytes(StandardCharsets.UTF_8));
        kafka.send(message).join();
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class RecorderConfiguration {

        @Bean
        BookingEventsRecorder bookingEventsRecorder() {
            return new BookingEventsRecorder();
        }

    }

    static class BookingEventsRecorder {

        private final Queue<ConsumerRecord<String, String>> received = new ConcurrentLinkedQueue<>();

        @KafkaListener(topics = Messaging.BOOKING_EVENTS_TOPIC, groupId = "test-recorder")
        void on(ConsumerRecord<String, String> message) {
            received.add(message);
        }

        long count(UUID bookingId, Class<?> type) {
            return received.stream().filter(message -> matches(message, bookingId, type)).count();
        }

        <T> T first(UUID bookingId, Class<T> type, JsonMapper json) {
            return received.stream().filter(message -> matches(message, bookingId, type)).findFirst()
                    .map(message -> json.readValue(message.value(), type)).orElseThrow();
        }

        private static boolean matches(ConsumerRecord<String, String> message, UUID bookingId, Class<?> type) {
            String eventType = new String(message.headers().lastHeader(Messaging.EVENT_TYPE_HEADER).value(), StandardCharsets.UTF_8);
            return message.key().equals(bookingId.toString()) && eventType.equals(type.getSimpleName());
        }

    }

}
