package dev.pots.portfolio.domain;

import dev.pots.money.Money;
import java.math.BigDecimal;
import java.util.UUID;

/**
 * Something that changes a pot's portfolio.
 *
 * <p>Every change is a set of <em>additions</em> (possibly negative) to cash and units. Adding
 * is commutative: applying a deposit and a trade in either order gives the same portfolio. That
 * matters because the two kinds arrive on different Kafka topics, which have no order between
 * them.
 */
public sealed interface PortfolioChange {

    /**
     * Returns the pot that changes.
     *
     * @return the pot id
     */
    UUID potId();

    /**
     * Money arrived in the pot.
     *
     * @param potId the pot
     * @param amount positive amount received
     */
    record CashReceived(UUID potId, Money amount) implements PortfolioChange {
    }

    /**
     * Units were bought or sold for the pot.
     *
     * @param potId the pot
     * @param isin instrument traded
     * @param buy true for a purchase, false for a sale
     * @param quantity positive number of units
     * @param price price per unit
     * @param amount positive cash value of the trade
     */
    record Trade(UUID potId, String isin, boolean buy, BigDecimal quantity, BigDecimal price, Money amount)
            implements PortfolioChange {

        /**
         * Returns the signed change in units: positive for a purchase, negative for a sale.
         *
         * @return units to add to the holding
         */
        public BigDecimal unitsDelta() {
            return buy ? quantity : quantity.negate();
        }

        /**
         * Returns the signed change in cash: a purchase spends cash, a sale brings it in.
         *
         * @return money to add to the cash balance
         */
        public Money cashDelta() {
            return buy ? amount.negate() : amount;
        }
    }
}
