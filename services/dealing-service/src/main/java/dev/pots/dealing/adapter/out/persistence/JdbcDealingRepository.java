package dev.pots.dealing.adapter.out.persistence;

import dev.pots.dealing.application.port.out.DealingRepository;
import dev.pots.dealing.domain.BulkOrder;
import dev.pots.dealing.domain.BulkOrderStatus;
import dev.pots.dealing.domain.Order;
import dev.pots.dealing.domain.OrderStatus;
import dev.pots.dealing.domain.Side;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Stores customer orders and bulk orders in MySQL. */
@Repository
class JdbcDealingRepository implements DealingRepository {

    private final JdbcClient jdbc;

    JdbcDealingRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean insertOrderIfAbsent(Order order, String idempotencyKey) {
        return jdbc.sql("""
                INSERT IGNORE INTO customer_order
                    (id, pot_id, isin, side, quantity, dealing_date, status, idempotency_key)
                VALUES (:id, :potId, :isin, :side, :quantity, :dealingDate, :status, :key)
                """)
                .param("id", order.id().toString())
                .param("potId", order.potId().toString())
                .param("isin", order.isin())
                .param("side", order.side().name())
                .param("quantity", order.quantity())
                .param("dealingDate", order.dealingDate())
                .param("status", order.status().name())
                .param("key", idempotencyKey)
                .update() == 1;
    }

    @Override
    public Optional<Order> findOrderByIdempotencyKey(UUID potId, String idempotencyKey) {
        return jdbc.sql("SELECT * FROM customer_order WHERE pot_id = :potId AND idempotency_key = :key")
                .param("potId", potId.toString())
                .param("key", idempotencyKey)
                .query(JdbcDealingRepository::toOrder)
                .optional();
    }

    @Override
    public Optional<Order> findOrder(UUID orderId) {
        return jdbc.sql("SELECT * FROM customer_order WHERE id = :id")
                .param("id", orderId.toString())
                .query(JdbcDealingRepository::toOrder)
                .optional();
    }

    @Override
    public List<Order> findOrdersOfPot(UUID potId) {
        return jdbc.sql("SELECT * FROM customer_order WHERE pot_id = :potId ORDER BY created_at DESC, id")
                .param("potId", potId.toString())
                .query(JdbcDealingRepository::toOrder)
                .list();
    }

    @Override
    public List<Group> groupsWithAcceptedOrders(LocalDate dealingDate) {
        return jdbc.sql("""
                SELECT DISTINCT isin, side FROM customer_order
                WHERE dealing_date = :dealingDate AND status = 'ACCEPTED'
                ORDER BY isin, side
                """)
                .param("dealingDate", dealingDate)
                .query((row, rowNumber) -> new Group(row.getString("isin"), Side.valueOf(row.getString("side"))))
                .list();
    }

    @Override
    public boolean aggregate(LocalDate dealingDate, Group group, UUID bulkOrderId) {
        // The bulk order row comes first because customer orders reference it. Its quantity is
        // filled in below from the orders that were actually claimed.
        jdbc.sql("""
                INSERT INTO bulk_order (id, dealing_date, isin, side, quantity, status)
                VALUES (:id, :dealingDate, :isin, :side, 0, 'PENDING')
                """)
                .param("id", bulkOrderId.toString())
                .param("dealingDate", dealingDate)
                .param("isin", group.isin())
                .param("side", group.side().name())
                .update();
        int claimed = jdbc.sql("""
                UPDATE customer_order SET status = 'AGGREGATED', bulk_order_id = :id
                WHERE dealing_date = :dealingDate AND isin = :isin AND side = :side AND status = 'ACCEPTED'
                """)
                .param("id", bulkOrderId.toString())
                .param("dealingDate", dealingDate)
                .param("isin", group.isin())
                .param("side", group.side().name())
                .update();
        if (claimed == 0) {
            // Another run closed this group in the meantime.
            jdbc.sql("DELETE FROM bulk_order WHERE id = :id").param("id", bulkOrderId.toString()).update();
            return false;
        }
        jdbc.sql("""
                UPDATE bulk_order
                SET quantity = (SELECT SUM(quantity) FROM customer_order WHERE bulk_order_id = :id)
                WHERE id = :id
                """)
                .param("id", bulkOrderId.toString())
                .update();
        return true;
    }

    @Override
    public List<BulkOrder> findPendingBulkOrders(LocalDate dealingDate) {
        return jdbc.sql("""
                SELECT * FROM bulk_order WHERE dealing_date = :dealingDate AND status = 'PENDING'
                ORDER BY isin, side
                """)
                .param("dealingDate", dealingDate)
                .query(JdbcDealingRepository::toBulkOrder)
                .list();
    }

    @Override
    public boolean transitionBulkOrder(UUID bulkOrderId, Set<BulkOrderStatus> from, BulkOrderStatus to) {
        // Guarded transition: the status check and the change are one atomic statement.
        return jdbc.sql("UPDATE bulk_order SET status = :to WHERE id = :id AND status IN (:from)")
                .param("to", to.name())
                .param("id", bulkOrderId.toString())
                .param("from", from.stream().map(Enum::name).toList())
                .update() == 1;
    }

    @Override
    public List<Order> findOrdersOfBulkOrder(UUID bulkOrderId) {
        return jdbc.sql("SELECT * FROM customer_order WHERE bulk_order_id = :id ORDER BY created_at, id")
                .param("id", bulkOrderId.toString())
                .query(JdbcDealingRepository::toOrder)
                .list();
    }

    @Override
    public void completeOrdersOfBulkOrder(UUID bulkOrderId, OrderStatus status) {
        jdbc.sql("UPDATE customer_order SET status = :status WHERE bulk_order_id = :id AND status = 'AGGREGATED'")
                .param("status", status.name())
                .param("id", bulkOrderId.toString())
                .update();
    }

    private static Order toOrder(ResultSet row, int rowNumber) throws SQLException {
        return new Order(
                UUID.fromString(row.getString("id")),
                UUID.fromString(row.getString("pot_id")),
                row.getString("isin"),
                Side.valueOf(row.getString("side")),
                row.getBigDecimal("quantity"),
                row.getObject("dealing_date", LocalDate.class),
                OrderStatus.valueOf(row.getString("status")));
    }

    private static BulkOrder toBulkOrder(ResultSet row, int rowNumber) throws SQLException {
        return new BulkOrder(
                UUID.fromString(row.getString("id")),
                row.getObject("dealing_date", LocalDate.class),
                row.getString("isin"),
                Side.valueOf(row.getString("side")),
                row.getBigDecimal("quantity"),
                BulkOrderStatus.valueOf(row.getString("status")));
    }
}
