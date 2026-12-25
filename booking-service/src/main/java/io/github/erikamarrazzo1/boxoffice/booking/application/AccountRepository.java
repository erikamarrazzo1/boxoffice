package io.github.erikamarrazzo1.boxoffice.booking.application;

import java.time.Instant;
import java.util.Optional;

import io.github.erikamarrazzo1.boxoffice.booking.domain.Account;

public interface AccountRepository {

    boolean addIfAbsent(Account account, Instant createdAt);

    Optional<Account> findByEmail(String email);

}
