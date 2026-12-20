package io.github.erikamarrazzo1.boxoffice.provider;

import java.math.BigDecimal;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
class PaymentController {

    private final PaymentSimulator simulator;

    PaymentController(PaymentSimulator simulator) {
        this.simulator = simulator;
    }

    @PostMapping("/api/payments")
    @ResponseStatus(HttpStatus.ACCEPTED)
    PaymentResponse create(@RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody PaymentRequest request) {
        return PaymentResponse.of(simulator.accept(idempotencyKey, request.reference()));
    }

    @GetMapping("/api/payments")
    PaymentResponse find(@RequestParam String reference) {
        return simulator.findByReference(reference).map(PaymentResponse::of)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @PostMapping("/api/refunds")
    PaymentResponse refund(@Valid @RequestBody RefundRequest request) {
        return PaymentResponse.of(simulator.refund(request.reference()));
    }

    record RefundRequest(@NotBlank String reference) {
    }

    record PaymentRequest(@NotBlank String reference, @NotNull @Positive BigDecimal amount, @NotBlank String currency) {
    }

    record PaymentResponse(UUID id, SimulatedPayment.Status status) {

        static PaymentResponse of(SimulatedPayment payment) {
            return new PaymentResponse(payment.id(), payment.status());
        }

    }

}
