package io.github.erikamarrazzo1.boxoffice.payments.domain;

public enum PaymentStatus {
    /** Stored, but the provider has not accepted the request yet. */
    PENDING,
    /** Accepted by the provider, waiting for the outcome. */
    REQUESTED,
    SUCCEEDED
}
