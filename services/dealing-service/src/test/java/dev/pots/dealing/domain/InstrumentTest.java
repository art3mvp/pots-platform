package dev.pots.dealing.domain;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.pots.money.Money;
import org.junit.jupiter.api.Test;

class InstrumentTest {

    @Test
    void needsANameAndAPositivePrice() {
        assertThatThrownBy(() -> new Instrument("IE00B4L5Y983", " ", Money.parse("82.14", "GBP")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Instrument("IE00B4L5Y983", "Global Equity ETF", Money.zero("GBP")))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
