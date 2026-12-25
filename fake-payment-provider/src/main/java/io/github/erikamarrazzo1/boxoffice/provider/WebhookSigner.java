package io.github.erikamarrazzo1.boxoffice.provider;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Instant;
import java.util.HexFormat;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.stereotype.Component;

@Component
class WebhookSigner {

    static final String HEADER = "Boxoffice-Signature";
    private static final String ALGORITHM = "HmacSHA256";

    private final byte[] secret;

    WebhookSigner(ProviderProperties properties) {
        this.secret = properties.webhookSecret().getBytes(StandardCharsets.UTF_8);
    }

    String sign(byte[] body, Instant now) {
        String timestamp = Long.toString(now.getEpochSecond());
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(new SecretKeySpec(secret, ALGORITHM));
            mac.update((timestamp + ".").getBytes(StandardCharsets.UTF_8));
            return "t=%s,v1=%s".formatted(timestamp, HexFormat.of().formatHex(mac.doFinal(body)));
        }
        catch (GeneralSecurityException ex) {
            throw new IllegalStateException(ex);
        }
    }

}
