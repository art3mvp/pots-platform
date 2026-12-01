package dev.pots.kafka;

/**
 * Thrown when a Kafka message cannot be understood at all (missing headers, broken JSON).
 *
 * <p>Retrying such a message can never succeed, so the error handler sends it straight to the
 * dead-letter topic instead of blocking the partition. This kind of message is often called a
 * poison pill.
 */
public class MalformedEventException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param message what was wrong
     * @param cause underlying parse error, if any
     */
    public MalformedEventException(String message, Throwable cause) {
        super(message, cause);
    }
}
