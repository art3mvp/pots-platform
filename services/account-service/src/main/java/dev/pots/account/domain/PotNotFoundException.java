package dev.pots.account.domain;

import java.util.UUID;

/** Thrown when a pot id does not exist. */
public class PotNotFoundException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param potId id that was looked up
     */
    public PotNotFoundException(UUID potId) {
        super("Pot not found: " + potId);
    }
}
