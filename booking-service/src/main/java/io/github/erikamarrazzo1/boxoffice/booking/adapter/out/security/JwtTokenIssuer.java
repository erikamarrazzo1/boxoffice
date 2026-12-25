package io.github.erikamarrazzo1.boxoffice.booking.adapter.out.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

import io.github.erikamarrazzo1.boxoffice.booking.application.AccessToken;
import io.github.erikamarrazzo1.boxoffice.booking.application.TokenIssuer;
import io.github.erikamarrazzo1.boxoffice.booking.domain.Account;

@Component
class JwtTokenIssuer implements TokenIssuer {

    private final JwtEncoder encoder;
    private final String issuer;
    private final Duration validity;
    private final Clock clock;

    JwtTokenIssuer(JwtEncoder encoder, @Value("${boxoffice.security.issuer}") String issuer,
            @Value("${boxoffice.security.token-validity}") Duration validity, Clock clock) {
        this.encoder = encoder;
        this.issuer = issuer;
        this.validity = validity;
        this.clock = clock;
    }

    @Override
    public AccessToken issue(Account account) {
        Instant now = clock.instant();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .subject(account.id().toString())
                .claim("email", account.email())
                .claim("roles", List.of(account.role().name()))
                .issuedAt(now)
                .expiresAt(now.plus(validity))
                .build();
        String token = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
        return new AccessToken(token, validity);
    }

}
