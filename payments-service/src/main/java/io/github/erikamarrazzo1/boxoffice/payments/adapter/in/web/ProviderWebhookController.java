package io.github.erikamarrazzo1.boxoffice.payments.adapter.in.web;

import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.github.erikamarrazzo1.boxoffice.payments.application.PaymentNotFoundException;
import io.github.erikamarrazzo1.boxoffice.payments.application.PaymentService;

@RestController
class ProviderWebhookController {

    private static final Logger log = LoggerFactory.getLogger(ProviderWebhookController.class);

    private final PaymentService payments;

    ProviderWebhookController(PaymentService payments) {
        this.payments = payments;
    }

    @PostMapping("/webhooks/payments")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void receive(@Valid @RequestBody ProviderWebhook webhook) {
        switch (webhook.type()) {
            case "payment.processing" -> payments.paymentProcessing(webhook.eventId(), webhook.reference());
            case "payment.succeeded" -> payments.paymentSucceeded(webhook.eventId(), webhook.reference());
            case "payment.failed" -> payments.paymentFailed(webhook.eventId(), webhook.reference());
            default -> log.warn("Ignoring webhook {} of unknown type {}", webhook.eventId(), webhook.type());
        }
    }

    @ExceptionHandler
    ProblemDetail notFound(PaymentNotFoundException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    record ProviderWebhook(@NotNull UUID eventId, @NotBlank String type, @NotNull UUID reference) {
    }

}
