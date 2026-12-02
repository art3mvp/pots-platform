package dev.pots.dealing.application.port.out;

import dev.pots.dealing.domain.BulkOrder;
import dev.pots.dealing.domain.BulkOrderStatus;
import dev.pots.dealing.domain.Order;
import dev.pots.dealing.domain.OrderStatus;
import dev.pots.dealing.domain.Side;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Outbound port: stores customer orders and bulk orders. */
public interface DealingRepository {

    /**
     * Inserts the order unless the pot already used the idempotency key.
     *
     * @param order order to insert
     * @param idempotencyKey key chosen by the caller
     * @return true if inserted; false if the key was already used for this pot
     */
    boolean insertOrderIfAbsent(Order order, String idempotencyKey);

    /**
     * Finds the order created with an idempotency key.
     *
     * @param potId pot the key belongs to
     * @param idempotencyKey key chosen by the caller
     * @return the order, if any
     */
    Optional<Order> findOrderByIdempotencyKey(UUID potId, String idempotencyKey);

    /**
     * Finds an order.
     *
     * @param orderId order to read
     * @return the order, if any
     */
    Optional<Order> findOrder(UUID orderId);

    /**
     * Finds the orders of a pot.
     *
     * @param potId pot to look up
     * @return the orders, newest first
     */
    List<Order> findOrdersOfPot(UUID potId);

    /**
     * Lists the instrument and side combinations that have accepted orders for a dealing date.
     *
     * @param dealingDate window to look at
     * @return one entry per combination
     */
    List<Group> groupsWithAcceptedOrders(LocalDate dealingDate);

    /**
     * Attaches every accepted order of a group to a bulk order and marks it aggregated, in one
     * statement, then stores the bulk order with the total quantity of exactly those orders.
     *
     * <p>Because the bulk order's quantity is computed from the rows that were claimed, it can
     * never disagree with its customer orders, even if orders arrive while this runs.
     *
     * @param dealingDate window being closed
     * @param group instrument and side
     * @param bulkOrderId id for the new bulk order
     * @return true if a bulk order was created; false if the group had no accepted orders left
     */
    boolean aggregate(LocalDate dealingDate, Group group, UUID bulkOrderId);

    /**
     * Finds the bulk orders of a dealing date that are not yet confirmed as sent.
     *
     * @param dealingDate window to look at
     * @return the pending bulk orders
     */
    List<BulkOrder> findPendingBulkOrders(LocalDate dealingDate);

    /**
     * Moves a bulk order to a new status, only if it is in one of the given statuses. The check
     * and the change are atomic.
     *
     * @param bulkOrderId bulk order to change
     * @param from statuses the bulk order may be in
     * @param to new status
     * @return true if it was moved
     */
    boolean transitionBulkOrder(UUID bulkOrderId, Set<BulkOrderStatus> from, BulkOrderStatus to);

    /**
     * Lists the customer orders of a bulk order.
     *
     * @param bulkOrderId bulk order
     * @return its customer orders
     */
    List<Order> findOrdersOfBulkOrder(UUID bulkOrderId);

    /**
     * Gives every customer order of a bulk order its final status.
     *
     * @param bulkOrderId bulk order
     * @param status {@link OrderStatus#FILLED} or {@link OrderStatus#REJECTED}
     */
    void completeOrdersOfBulkOrder(UUID bulkOrderId, OrderStatus status);

    /**
     * One instrument and side.
     *
     * @param isin instrument
     * @param side buy or sell
     */
    record Group(String isin, Side side) {
    }
}
