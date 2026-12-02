package dev.pots.dealing.adapter.fix;

import org.springframework.boot.context.properties.ConfigurationProperties;
import quickfix.SessionID;

/**
 * Settings of the FIX session with the broker.
 *
 * @param enabled whether to connect at all; tests of other parts switch it off
 * @param host host of the broker's FIX acceptor
 * @param port port of the broker's FIX acceptor
 * @param senderCompId FIX name of this service
 * @param targetCompId FIX name of the broker
 * @param currency currency assumed when an execution report does not state one
 */
@ConfigurationProperties("pots.broker.fix")
public record FixProperties(
        boolean enabled, String host, int port, String senderCompId, String targetCompId, String currency) {

    /**
     * Returns the id of the one session this service has with the broker.
     *
     * @return the session id
     */
    public SessionID sessionId() {
        return new SessionID("FIX.4.4", senderCompId, targetCompId);
    }
}
