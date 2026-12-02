package dev.pots.account.domain;

import java.util.UUID;

/** Thrown when the ISA allowance is asked for an account that is not an ISA. */
public class NoIsaAllowanceException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param accountId account that has no allowance
     * @param type its account type
     */
    public NoIsaAllowanceException(UUID accountId, AccountType type) {
        super("Account " + accountId + " is a " + type + " and has no ISA allowance");
    }
}
