package dev.pots.dealing.application.port.out;

import dev.pots.dealing.domain.BulkOrder;

/** Outbound port: the executing broker. */
public interface BrokerGateway {

    /**
     * Sends a bulk order to the broker as a market order. The outcome arrives later through
     * {@code HandleExecutionUseCase}.
     *
     * <p>The same bulk order may be sent more than once (after a crash, for example). The bulk
     * order id is the client order id, and the broker refuses a repeated one, so a repeat
     * cannot trade twice.
     *
     * @param order bulk order to send
     * @throws IllegalStateException if the connection to the broker is down
     */
    void send(BulkOrder order);
}
