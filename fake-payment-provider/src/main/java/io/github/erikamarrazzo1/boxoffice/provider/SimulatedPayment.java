package io.github.erikamarrazzo1.boxoffice.provider;

import java.util.UUID;

record SimulatedPayment(UUID id, String reference, Status status) {

    enum Status {
        PENDING, SUCCEEDED, FAILED, REFUNDED
    }

    SimulatedPayment with(Status newStatus) {
        return new SimulatedPayment(id, reference, newStatus);
    }

}
