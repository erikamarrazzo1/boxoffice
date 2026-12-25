package io.github.erikamarrazzo1.boxoffice.payments.adapter.in.web;

import java.util.UUID;

import jakarta.validation.Validator;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import io.github.erikamarrazzo1.boxoffice.payments.application.PaymentNotFoundException;
import io.github.erikamarrazzo1.boxoffice.payments.application.PaymentService;

@RestController
class ProviderWebhookController {

    private static final Logger log = LoggerFactory.getLogger(ProviderWebhookController.class);

    private static final String SIGNATURE_HEADER = "Boxoffice-Signature";

    private final PaymentService payments;
    private final WebhookSignatureVerifier signatures;
    private final JsonMapper json;
    private final Validator validator;

    ProviderWebhookController(PaymentService payments, WebhookSignatureVerifier signatures, JsonMapper json,
            Validator validator) {
        this.payments = payments;
        this.signatures = signatures;
        this.json = json;
        this.validator = validator;
    }

    @PostMapping("/webhooks/payments")
    ResponseEntity<Void> receive(@RequestHeader(name = SIGNATURE_HEADER, required = false) String signature,
            @RequestBody byte[] body) {
        if (!signatures.isValid(signature, body)) {
            log.warn("Rejecting a webhook with a missing or invalid signature");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        ProviderWebhook webhook = read(body);
        switch (webhook.type()) {
            case "payment.processing" -> payments.paymentProcessing(webhook.eventId(), webhook.reference());
            case "payment.succeeded" -> payments.paymentSucceeded(webhook.eventId(), webhook.reference());
            case "payment.failed" -> payments.paymentFailed(webhook.eventId(), webhook.reference());
            default -> log.warn("Ignoring webhook {} of unknown type {}", webhook.eventId(), webhook.type());
        }
        return ResponseEntity.noContent().build();
    }

    private ProviderWebhook read(byte[] body) {
        try {
            ProviderWebhook webhook = json.readValue(body, ProviderWebhook.class);
            if (!validator.validate(webhook).isEmpty()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid webhook");
            }
            return webhook;
        }
        catch (JacksonException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unreadable webhook");
        }
    }

    @ExceptionHandler
    ProblemDetail notFound(PaymentNotFoundException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    record ProviderWebhook(@NotNull UUID eventId, @NotBlank String type, @NotNull UUID reference) {
    }

}
