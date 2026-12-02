package dev.pots.account.domain;

import java.util.UUID;

/** Thrown when a deposit does not exist. */
public class DepositNotFoundException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param depositId id that was looked up
     */
    public DepositNotFoundException(UUID depositId) {
        super("No deposit " + depositId);
    }
}
