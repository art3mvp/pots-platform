package dev.pots.dealing.application.port.in;

import dev.pots.dealing.domain.Order;
import java.util.List;
import java.util.UUID;

/** Inbound port: reads orders. */
public interface ViewOrderQuery {

    /**
     * Returns an order.
     *
     * @param orderId order to read
     * @return the order
     * @throws dev.pots.dealing.domain.OrderNotFoundException if it does not exist
     */
    Order order(UUID orderId);

    /**
     * Lists the orders of a pot.
     *
     * @param potId pot to read
     * @return the orders, newest first; empty if the pot has none
     */
    List<Order> orders(UUID potId);
}
