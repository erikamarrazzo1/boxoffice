package io.github.erikamarrazzo1.boxoffice.booking.adapter.in.web;

import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.github.erikamarrazzo1.boxoffice.booking.application.AccessToken;
import io.github.erikamarrazzo1.boxoffice.booking.application.AccountService;
import io.github.erikamarrazzo1.boxoffice.booking.domain.Account;
import io.github.erikamarrazzo1.boxoffice.booking.domain.Role;

@RestController
@RequestMapping("/api/auth")
class AuthController {

    private final AccountService accounts;

    AuthController(AccountService accounts) {
        this.accounts = accounts;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    AccountResponse register(@Valid @RequestBody Credentials credentials) {
        Account account = accounts.register(credentials.email(), credentials.password());
        return new AccountResponse(account.id(), account.email(), account.role());
    }

    @PostMapping("/login")
    TokenResponse login(@Valid @RequestBody Credentials credentials) {
        AccessToken token = accounts.login(credentials.email(), credentials.password());
        return new TokenResponse(token.value(), "Bearer", token.expiresIn().toSeconds());
    }

    record Credentials(
            @Schema(example = "ada@example.com") @NotBlank @Email @Size(max = 254) String email,
            @Schema(example = "ada-password") @NotBlank @Size(min = 8, max = 72) String password) {
    }

    record AccountResponse(UUID id, String email, Role role) {
    }

    record TokenResponse(String accessToken, String tokenType, long expiresIn) {
    }

}
