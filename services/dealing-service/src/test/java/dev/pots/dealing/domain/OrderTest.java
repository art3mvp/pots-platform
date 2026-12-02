package dev.pots.dealing.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OrderTest {

    private static final LocalDate DATE = LocalDate.of(2026, 12, 2);

    @Test
    void acceptedOrderStartsInStatusAccepted() {
        Order order = Order.accept(UUID.randomUUID(), "IE00B4L5Y983", Side.BUY, new BigDecimal("1.2345"), DATE);

        assertThat(order.status()).isEqualTo(OrderStatus.ACCEPTED);
        assertThat(order.dealingDate()).isEqualTo(DATE);
    }

    @Test
    void malformedIsinIsRefused() {
        assertThatThrownBy(() -> Order.accept(UUID.randomUUID(), "not-an-isin", Side.BUY, BigDecimal.ONE, DATE))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void quantityMustBePositive() {
        assertThatThrownBy(() -> Order.accept(UUID.randomUUID(), "IE00B4L5Y983", Side.SELL, BigDecimal.ZERO, DATE))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void quantityFinerThanFourDecimalPlacesIsRefused() {
        assertThatThrownBy(() -> Order.accept(UUID.randomUUID(), "IE00B4L5Y983", Side.BUY, new BigDecimal("0.00001"), DATE))
                .isInstanceOf(IllegalArgumentException.class);
        // Trailing zeros do not count as extra precision.
        Order.accept(UUID.randomUUID(), "IE00B4L5Y983", Side.BUY, new BigDecimal("1.500000"), DATE);
    }
}
