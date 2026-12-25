package io.github.erikamarrazzo1.boxoffice.booking.adapter.in.web;

import java.util.UUID;

import org.springframework.security.oauth2.jwt.Jwt;

import io.github.erikamarrazzo1.boxoffice.booking.application.Requester;
import io.github.erikamarrazzo1.boxoffice.booking.domain.Customer;
import io.github.erikamarrazzo1.boxoffice.booking.domain.Role;

final class Requesters {

    private Requesters() {
    }

    static Customer customer(Jwt jwt) {
        return new Customer(UUID.fromString(jwt.getSubject()), jwt.getClaimAsString("email"));
    }

    static Requester requester(Jwt jwt) {
        return new Requester(UUID.fromString(jwt.getSubject()), jwt.getClaimAsStringList("roles").contains(Role.ADMIN.name()));
    }

}
