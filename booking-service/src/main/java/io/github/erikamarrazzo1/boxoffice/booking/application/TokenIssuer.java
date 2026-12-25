package io.github.erikamarrazzo1.boxoffice.booking.application;

import io.github.erikamarrazzo1.boxoffice.booking.domain.Account;

public interface TokenIssuer {

    AccessToken issue(Account account);

}
