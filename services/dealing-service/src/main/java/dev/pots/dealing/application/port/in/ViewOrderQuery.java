package dev.pots.dealing.application.port.in;

import dev.pots.dealing.domain.Order;
import java.util.UUID;

/** Inbound port: reads an order. */
public interface ViewOrderQuery {

    /**
     * Returns an order.
     *
     * @param orderId order to read
     * @return the order
     * @throws dev.pots.dealing.domain.OrderNotFoundException if it does not exist
     */
    Order order(UUID orderId);
}
