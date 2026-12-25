package io.github.erikamarrazzo1.boxoffice.booking.application;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import io.github.erikamarrazzo1.boxoffice.booking.domain.Account;
import io.github.erikamarrazzo1.boxoffice.booking.domain.Role;

@Service
public class AccountService {

    private static final int MAX_PASSWORD_BYTES = 72;

    private final AccountRepository accounts;
    private final PasswordEncoder passwordEncoder;
    private final TokenIssuer tokens;
    private final Clock clock;
    private final String unusedHash;

    public AccountService(AccountRepository accounts, PasswordEncoder passwordEncoder, TokenIssuer tokens, Clock clock) {
        this.accounts = accounts;
        this.passwordEncoder = passwordEncoder;
        this.tokens = tokens;
        this.clock = clock;
        this.unusedHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    public Account register(String email, String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw new InvalidPasswordException("Password must be at most %d bytes".formatted(MAX_PASSWORD_BYTES));
        }
        Account account = newAccount(email, password, Role.CUSTOMER);
        if (!accounts.addIfAbsent(account, clock.instant())) {
            throw new EmailAlreadyRegisteredException(account.email());
        }
        return account;
    }

    public void ensureAdminExists(String email, String password) {
        accounts.addIfAbsent(newAccount(email, password, Role.ADMIN), clock.instant());
    }

    public AccessToken login(String email, String password) {
        Optional<Account> account = accounts.findByEmail(normalize(email));
        // Checked even for unknown emails, so that response times do not reveal which emails exist.
        String hash = account.map(Account::passwordHash).orElse(unusedHash);
        if (!passwordEncoder.matches(password, hash) || account.isEmpty()) {
            throw new InvalidCredentialsException();
        }
        return tokens.issue(account.get());
    }

    private Account newAccount(String email, String password, Role role) {
        return new Account(UUID.randomUUID(), normalize(email), passwordEncoder.encode(password), role);
    }

    private static String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

}
