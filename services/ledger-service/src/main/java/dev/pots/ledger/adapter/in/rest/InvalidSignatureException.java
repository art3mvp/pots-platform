package dev.pots.ledger.adapter.in.rest;

/** Thrown when a webhook call is not signed with the shared secret. */
public class InvalidSignatureException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /** Creates the exception. */
    public InvalidSignatureException() {
        super("Missing or invalid signature");
    }
}
