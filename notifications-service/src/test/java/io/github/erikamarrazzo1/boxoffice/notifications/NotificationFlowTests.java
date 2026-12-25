package io.github.erikamarrazzo1.boxoffice.notifications;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import javax.crypto.SecretKey;

import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.json.JsonMapper;

import io.github.erikamarrazzo1.boxoffice.notifications.application.NotificationService;
import io.github.erikamarrazzo1.boxoffice.notifications.domain.Notification;
import io.github.erikamarrazzo1.boxoffice.events.BookingCancelled;
import io.github.erikamarrazzo1.boxoffice.events.BookingConfirmed;
import io.github.erikamarrazzo1.boxoffice.events.BookingExpired;
import io.github.erikamarrazzo1.boxoffice.events.Messaging;
import io.github.erikamarrazzo1.boxoffice.events.RefundRequested;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class NotificationFlowTests {

    @Autowired
    private NotificationService notifications;
    @Autowired
    private KafkaTemplate<String, String> kafka;
    @Autowired
    private JsonMapper json;
    @Autowired
    private MockMvcTester mvc;
    @Autowired
    private SecretKey jwtKey;

    @Test
    void anEventDeliveredFiveTimesSendsOneNotification() {
        BookingConfirmed event = new BookingConfirmed(UUID.randomUUID(), Instant.now(), UUID.randomUUID(),
                "ada@example.com", "Metropolis", "Room 1", Instant.parse("2030-01-01T20:30:00Z"), 3, 7);

        for (int i = 0; i < 5; i++) {
            send("BookingConfirmed", json.writeValueAsString(event), event.bookingId());
        }

        await().during(Duration.ofSeconds(2)).atMost(Duration.ofSeconds(20))
                .until(() -> notifications.findByBooking(event.bookingId()).size() == 1);
        Notification sent = notifications.findByBooking(event.bookingId()).get(0);
        assertThat(sent.recipient()).isEqualTo("ada@example.com");
        assertThat(sent.subject()).isEqualTo("Your booking for Metropolis is confirmed");
        assertThat(sent.body()).isEqualTo("Metropolis, Room 1. Row 3, seat 7. Starts on 1 January 2030 at 20:30 UTC.");
    }

    @Test
    void notificationsAreVisibleOnlyToTheRecipientAndAdmins() {
        BookingConfirmed event = new BookingConfirmed(UUID.randomUUID(), Instant.now(), UUID.randomUUID(),
                "ada@example.com", "Metropolis", "Room 1", Instant.parse("2030-01-01T20:30:00Z"), 2, 2);
        send("BookingConfirmed", json.writeValueAsString(event), event.bookingId());
        await().atMost(Duration.ofSeconds(20)).until(() -> notifications.findByBooking(event.bookingId()).size() == 1);

        assertThat(mvc.get().uri("/api/notifications?bookingId={id}", event.bookingId())).hasStatus(401);
        assertThat(visibleTo(event.bookingId(), "ada@example.com", "CUSTOMER")).isEqualTo(1);
        assertThat(visibleTo(event.bookingId(), "bob@example.com", "CUSTOMER")).isZero();
        assertThat(visibleTo(event.bookingId(), "admin@example.com", "ADMIN")).isEqualTo(1);
    }

    private int visibleTo(UUID bookingId, String email, String role) {
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer("boxoffice").subject(UUID.randomUUID().toString())
                .claim("email", email).claim("roles", List.of(role))
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60)).build();
        String token = NimbusJwtEncoder.withSecretKey(jwtKey).build()
                .encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        MvcTestResult response = mvc.get().uri("/api/notifications?bookingId={id}", bookingId)
                .header("Authorization", "Bearer " + token).exchange();
        assertThat(response).hasStatusOk();
        return json.readTree(response.getResponse().getContentAsByteArray()).size();
    }

    @Test
    void cancelledExpiredAndRefundedBookingsAreNotified() {
        Instant startsAt = Instant.parse("2030-01-01T20:30:00Z");
        BookingCancelled cancelled = new BookingCancelled(UUID.randomUUID(), Instant.now(), UUID.randomUUID(),
                "ada@example.com", "Metropolis", startsAt);
        BookingExpired expired = new BookingExpired(UUID.randomUUID(), Instant.now(), UUID.randomUUID(),
                "bob@example.com", "Metropolis", startsAt);

        send("BookingCancelled", json.writeValueAsString(cancelled), cancelled.bookingId());
        RefundRequested refund = new RefundRequested(UUID.randomUUID(), Instant.now(), expired.bookingId(),
                UUID.randomUUID(), "bob@example.com", "Metropolis", startsAt);
        send("BookingExpired", json.writeValueAsString(expired), expired.bookingId());
        send("RefundRequested", json.writeValueAsString(refund), refund.bookingId());

        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> {
            assertThat(notifications.findByBooking(cancelled.bookingId())).extracting(Notification::subject)
                    .containsExactly("Your booking for Metropolis was cancelled");
            assertThat(notifications.findByBooking(expired.bookingId())).extracting(Notification::subject)
                    .containsExactly("Your booking for Metropolis has expired", "Your payment for Metropolis will be refunded");
        });
    }

    @Test
    void anUnreadableMessageDoesNotBlockTheFollowingOnes() {
        BookingConfirmed event = new BookingConfirmed(UUID.randomUUID(), Instant.now(), UUID.randomUUID(),
                "ada@example.com", "Metropolis", "Room 1", Instant.parse("2030-01-01T20:30:00Z"), 1, 1);

        send("BookingConfirmed", "not json", event.bookingId());
        send("BookingConfirmed", json.writeValueAsString(event), event.bookingId());

        await().atMost(Duration.ofSeconds(40)).until(() -> notifications.findByBooking(event.bookingId()).size() == 1);
    }

    private void send(String type, String payload, UUID key) {
        var message = new ProducerRecord<>(Messaging.BOOKING_EVENTS_TOPIC, key.toString(), payload);
        message.headers().add(Messaging.EVENT_TYPE_HEADER, type.getBytes(StandardCharsets.UTF_8));
        kafka.send(message).join();
    }

}
