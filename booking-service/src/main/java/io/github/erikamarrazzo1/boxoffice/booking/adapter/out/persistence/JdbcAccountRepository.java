package io.github.erikamarrazzo1.boxoffice.booking.adapter.out.persistence;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import io.github.erikamarrazzo1.boxoffice.booking.application.AccountRepository;
import io.github.erikamarrazzo1.boxoffice.booking.domain.Account;
import io.github.erikamarrazzo1.boxoffice.booking.domain.Role;

@Repository
class JdbcAccountRepository implements AccountRepository {

    private final JdbcClient jdbc;

    JdbcAccountRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean addIfAbsent(Account account, Instant createdAt) {
        return jdbc.sql("""
                insert into accounts (id, email, password_hash, role, created_at)
                values (:id, :email, :passwordHash, :role, :createdAt)
                on conflict (email) do nothing
                """)
                .param("id", account.id())
                .param("email", account.email())
                .param("passwordHash", account.passwordHash())
                .param("role", account.role().name())
                .param("createdAt", createdAt.atOffset(ZoneOffset.UTC))
                .update() == 1;
    }

    @Override
    public Optional<Account> findByEmail(String email) {
        return jdbc.sql("select id, email, password_hash, role from accounts where email = :email")
                .param("email", email)
                .query((row, index) -> new Account(row.getObject("id", UUID.class), row.getString("email"),
                        row.getString("password_hash"), Role.valueOf(row.getString("role"))))
                .optional();
    }

}
