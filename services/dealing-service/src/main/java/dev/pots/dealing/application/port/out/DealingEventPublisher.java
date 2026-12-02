package dev.pots.dealing.application.port.out;

import dev.pots.dealing.domain.Order;
import dev.pots.money.Money;
import java.math.BigDecimal;

/**
 * Outbound port: announces order outcomes to the rest of the platform.
 *
 * <p>Implementations must take part in the caller's database transaction.
 */
public interface DealingEventPublisher {

    /**
     * Announces that an order was executed.
     *
     * @param order the order
     * @param price price per unit
     * @param amount quantity times price, rounded to the currency's minor unit
     */
    void orderFilled(Order order, BigDecimal price, Money amount);

    /**
     * Announces that an order was not executed.
     *
     * @param order the order
     * @param reason short text given by the broker
     */
    void orderRejected(Order order, String reason);
}
