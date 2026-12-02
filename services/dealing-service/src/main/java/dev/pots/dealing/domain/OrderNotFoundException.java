package dev.pots.dealing.domain;

import java.util.UUID;

/** Thrown when an order does not exist. */
public class OrderNotFoundException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param orderId id that was looked up
     */
    public OrderNotFoundException(UUID orderId) {
        super("No order " + orderId);
    }
}
