package dev.pots.account.domain;

import java.util.UUID;

/** Thrown when an account id does not exist. */
public class AccountNotFoundException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param accountId id that was looked up
     */
    public AccountNotFoundException(UUID accountId) {
        super("Account not found: " + accountId);
    }
}
