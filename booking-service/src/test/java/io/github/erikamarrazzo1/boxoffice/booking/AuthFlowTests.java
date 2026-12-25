package io.github.erikamarrazzo1.boxoffice.booking;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Currency;
import java.util.List;
import java.util.UUID;

import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.json.JsonMapper;

import io.github.erikamarrazzo1.boxoffice.booking.application.ScreeningService;
import io.github.erikamarrazzo1.boxoffice.booking.domain.Money;
import io.github.erikamarrazzo1.boxoffice.booking.domain.Screening;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AuthFlowTests {

    private static final String PASSWORD = "password-123";

    @Autowired
    private MockMvcTester mvc;
    @Autowired
    private ScreeningService screenings;
    @Autowired
    private JdbcClient jdbc;
    @Autowired
    private JsonMapper json;

    private String email;
    private UUID seatId;

    @BeforeEach
    void setUp() {
        email = UUID.randomUUID() + "@example.com";
        Screening screening = screenings.schedule("Metropolis", "Room 1", Instant.now().plus(Duration.ofDays(1)),
                new Money(new BigDecimal("9.50"), Currency.getInstance("EUR")), 1, 1);
        seatId = screenings.seats(screening.id()).get(0).seat().id();
    }

    @Test
    void aRegisteredCustomerCanLogInAndBook() {
        assertThat(register(email, PASSWORD)).hasStatus(201).bodyJson().extractingPath("$.role").isEqualTo("CUSTOMER");
        String token = login(email, PASSWORD);

        assertThat(book(token)).hasStatus(201);
        assertThat(jdbc.sql("select customer_email from bookings where seat_id = :seat").param("seat", seatId)
                .query(String.class).single()).isEqualTo(email);
    }

    @Test
    void passwordsAreStoredAsHashes() {
        register(email, PASSWORD);

        String hash = jdbc.sql("select password_hash from accounts where email = :email").param("email", email)
                .query(String.class).single();
        assertThat(hash).startsWith("{bcrypt}").doesNotContain(PASSWORD);
    }

    @Test
    void anEmailCanBeRegisteredOnlyOnceIgnoringCase() {
        register(email, PASSWORD);

        assertThat(register(email.toUpperCase(), PASSWORD)).hasStatus(409);
    }

    @Test
    void rejectsShortPasswords() {
        assertThat(register(email, "short")).hasStatus(400);
    }

    @Test
    void rejectsPasswordsLongerThanBcryptCanHash() {
        String accented = "è".repeat(40);

        assertThat(register(email, accented)).hasStatus(400);
        assertThat(loginRequest("admin@example.com", accented)).hasStatus(401);
    }

    @Test
    void wrongPasswordAndUnknownEmailGetTheSameAnswer() {
        register(email, PASSWORD);

        MvcTestResult wrongPassword = loginRequest(email, "wrong-password");
        MvcTestResult unknownEmail = loginRequest("nobody@example.com", PASSWORD);

        assertThat(wrongPassword).hasStatus(401);
        assertThat(unknownEmail).hasStatus(401);
        assertThat(wrongPassword.getResponse().getContentAsByteArray()).isEqualTo(unknownEmail.getResponse().getContentAsByteArray());
    }

    @Test
    void anonymousUsersCanOnlyBrowse() {
        assertThat(mvc.get().uri("/api/screenings")).hasStatus(200);
        assertThat(book(null)).hasStatus(401);
        assertThat(mvc.get().uri("/api/bookings/{id}", UUID.randomUUID())).hasStatus(401);
    }

    @Test
    void onlyAdminsCanScheduleScreenings() {
        register(email, PASSWORD);

        assertThat(schedule(login(email, PASSWORD))).hasStatus(403);
        assertThat(schedule(login("admin@example.com", "admin-password"))).hasStatus(201);
    }

    @Test
    void customersSeeOnlyTheirOwnBookings() {
        register(email, PASSWORD);
        String other = UUID.randomUUID() + "@example.com";
        register(other, PASSWORD);
        String bookingId = json.readTree(book(login(email, PASSWORD)).getResponse().getContentAsByteArray()).get("id").asString();

        assertThat(getBooking(bookingId, login(email, PASSWORD))).hasStatus(200);
        assertThat(getBooking(bookingId, login(other, PASSWORD))).hasStatus(404);
        assertThat(getBooking(bookingId, login("admin@example.com", "admin-password"))).hasStatus(200);
    }

    @Test
    void rejectsTokensNotSignedByUs() {
        byte[] otherKey = Base64.getDecoder().decode("c2lnbmVkLWJ5LXNvbWVvbmUtZWxzZS0zMi1ieXRlcyE=");
        var encoder = NimbusJwtEncoder.withSecretKey(new SecretKeySpec(otherKey, "HmacSHA256")).build();
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer("boxoffice").subject(UUID.randomUUID().toString())
                .claim("email", email).claim("roles", List.of("ADMIN"))
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60)).build();
        String forged = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();

        assertThat(schedule(forged)).hasStatus(401);
    }

    private MvcTestResult register(String email, String password) {
        return mvc.post().uri("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password)).exchange();
    }

    private MvcTestResult loginRequest(String email, String password) {
        return mvc.post().uri("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password)).exchange();
    }

    private String login(String email, String password) {
        MvcTestResult response = loginRequest(email, password);
        assertThat(response).hasStatus(200);
        return json.readTree(response.getResponse().getContentAsByteArray()).get("accessToken").asString();
    }

    private MvcTestResult book(String token) {
        var request = mvc.post().uri("/api/bookings").contentType(MediaType.APPLICATION_JSON)
                .content("{\"seatId\":\"%s\"}".formatted(seatId));
        return token == null ? request.exchange() : request.header("Authorization", "Bearer " + token).exchange();
    }

    private MvcTestResult schedule(String token) {
        return mvc.post().uri("/api/screenings").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"movie": "Metropolis", "room": "Room 1", "startsAt": "2035-01-01T20:30:00Z",
                         "price": 9.50, "currency": "EUR", "rows": 1, "seatsPerRow": 1}
                        """).exchange();
    }

    private MvcTestResult getBooking(String bookingId, String token) {
        return mvc.get().uri("/api/bookings/{id}", bookingId).header("Authorization", "Bearer " + token).exchange();
    }

}
