package io.github.erikamarrazzo1.boxoffice.payments.adapter.out.provider;

import java.math.BigDecimal;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import io.github.erikamarrazzo1.boxoffice.payments.application.PaymentProvider;
import io.github.erikamarrazzo1.boxoffice.payments.application.ProviderStatus;
import io.github.erikamarrazzo1.boxoffice.payments.domain.Payment;

@Component
class HttpPaymentProvider implements PaymentProvider {

    private final RestClient http;

    HttpPaymentProvider(RestClient.Builder http, @Value("${payments.provider.base-url}") String baseUrl) {
        this.http = http.baseUrl(baseUrl).build();
    }

    @Override
    public void request(Payment payment) {
        http.post().uri("/api/payments")
                .header("Idempotency-Key", payment.id().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .body(new PaymentRequest(payment.id(), payment.amount(), payment.currency()))
                .retrieve()
                .toBodilessEntity();
    }

    @Override
    public ProviderStatus findStatus(UUID paymentId) {
        try {
            return http.get().uri("/api/payments?reference={reference}", paymentId)
                    .retrieve()
                    .requiredBody(PaymentStatusResponse.class)
                    .status();
        }
        catch (HttpClientErrorException.NotFound ex) {
            return ProviderStatus.NOT_FOUND;
        }
    }

    @Override
    public void refund(UUID paymentId) {
        http.post().uri("/api/refunds")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new RefundRequest(paymentId))
                .retrieve()
                .toBodilessEntity();
    }

    record RefundRequest(UUID reference) {
    }

    record PaymentStatusResponse(ProviderStatus status) {
    }

    record PaymentRequest(UUID reference, BigDecimal amount, String currency) {
    }

}
