package dev.pots.dealing.application;

import dev.pots.dealing.application.port.in.CloseDealingWindowUseCase;
import dev.pots.dealing.application.port.in.HandleExecutionUseCase;
import dev.pots.dealing.application.port.in.PlaceOrderUseCase;
import dev.pots.dealing.application.port.in.ViewOrderQuery;
import dev.pots.dealing.application.port.out.BrokerGateway;
import dev.pots.dealing.application.port.out.DealingEventPublisher;
import dev.pots.dealing.application.port.out.DealingRepository;
import dev.pots.dealing.domain.BulkOrder;
import dev.pots.dealing.domain.BulkOrderStatus;
import dev.pots.dealing.domain.DealingCalendar;
import dev.pots.dealing.domain.Order;
import dev.pots.dealing.domain.OrderNotFoundException;
import dev.pots.dealing.domain.OrderStatus;
import dev.pots.money.Money;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Currency;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;

/**
 * Takes customer orders, closes the daily dealing window and applies the broker's answers.
 *
 * <p>Closing a window has two steps with different failure behaviour, which is why they are
 * separate:
 *
 * <ol>
 *   <li><b>Aggregate</b>, in one database transaction: attach the accepted orders to new bulk
 *       orders. It either happens completely or not at all.
 *   <li><b>Send</b> each pending bulk order to the broker, then mark it sent. If the service
 *       dies between the two, the bulk order is still pending and the next run sends it again.
 *       That is safe because the broker refuses a client order id it has already seen. So the
 *       send is "at least once" on our side and "at most once" at the broker: exactly one trade.
 * </ol>
 */
@Service
public class DealingService
        implements PlaceOrderUseCase, ViewOrderQuery, CloseDealingWindowUseCase, HandleExecutionUseCase {

    /** A fill may overtake our own "sent" mark, so both statuses can receive the answer. */
    private static final Set<BulkOrderStatus> WITH_BROKER = Set.of(BulkOrderStatus.PENDING, BulkOrderStatus.SENT);

    private final DealingRepository repository;
    private final BrokerGateway broker;
    private final DealingEventPublisher events;
    private final TransactionOperations transaction;
    private final Clock clock;

    /**
     * Creates the service.
     *
     * @param repository order storage
     * @param broker the executing broker
     * @param events announces order outcomes
     * @param transaction runs a block in one database transaction
     * @param clock source of the current time, for the dealing cut-off
     */
    public DealingService(
            DealingRepository repository, BrokerGateway broker, DealingEventPublisher events,
            TransactionOperations transaction, Clock clock) {
        this.repository = repository;
        this.broker = broker;
        this.events = events;
        this.transaction = transaction;
        this.clock = clock;
    }

    @Override
    @Transactional
    public Order place(Command command) {
        Order order = Order.accept(command.potId(), command.isin(), command.side(), command.quantity(),
                DealingCalendar.dealingDateFor(clock.instant()));
        if (repository.insertOrderIfAbsent(order, command.idempotencyKey())) {
            return order;
        }
        return repository.findOrderByIdempotencyKey(command.potId(), command.idempotencyKey()).orElseThrow();
    }

    @Override
    @Transactional(readOnly = true)
    public Order order(UUID orderId) {
        return repository.findOrder(orderId).orElseThrow(() -> new OrderNotFoundException(orderId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Order> orders(UUID potId) {
        return repository.findOrdersOfPot(potId);
    }

    @Override
    public int close(LocalDate dealingDate) {
        transaction.executeWithoutResult(status -> repository.groupsWithAcceptedOrders(dealingDate)
                .forEach(group -> repository.aggregate(dealingDate, group, UUID.randomUUID())));

        int sent = 0;
        for (BulkOrder bulkOrder : repository.findPendingBulkOrders(dealingDate)) {
            broker.send(bulkOrder);
            repository.transitionBulkOrder(bulkOrder.id(), Set.of(BulkOrderStatus.PENDING), BulkOrderStatus.SENT);
            sent++;
        }
        return sent;
    }

    @Override
    @Transactional
    public void filled(UUID bulkOrderId, BigDecimal price, String currency) {
        if (!repository.transitionBulkOrder(bulkOrderId, WITH_BROKER, BulkOrderStatus.FILLED)) {
            return;
        }
        int minorDigits = Currency.getInstance(currency).getDefaultFractionDigits();
        for (Order order : repository.findOrdersOfBulkOrder(bulkOrderId)) {
            // Every order gets the same price. Each amount is rounded on its own, so the amounts
            // can differ from the bulk total by a few pence; a real firm books that difference
            // to its own account.
            BigDecimal amount = order.quantity().multiply(price).setScale(minorDigits, RoundingMode.HALF_EVEN);
            events.orderFilled(order, price, Money.parse(amount.toPlainString(), currency));
        }
        repository.completeOrdersOfBulkOrder(bulkOrderId, OrderStatus.FILLED);
    }

    @Override
    @Transactional
    public void rejected(UUID bulkOrderId, String reason) {
        if (!repository.transitionBulkOrder(bulkOrderId, WITH_BROKER, BulkOrderStatus.REJECTED)) {
            return;
        }
        repository.findOrdersOfBulkOrder(bulkOrderId).forEach(order -> events.orderRejected(order, reason));
        repository.completeOrdersOfBulkOrder(bulkOrderId, OrderStatus.REJECTED);
    }
}
