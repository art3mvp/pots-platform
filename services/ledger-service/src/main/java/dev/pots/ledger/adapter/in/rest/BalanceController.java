package dev.pots.ledger.adapter.in.rest;

import dev.pots.ledger.application.port.in.ViewBalanceQuery;
import dev.pots.ledger.domain.LedgerAccountRef;
import dev.pots.money.Money;
import java.util.Currency;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** REST API for authoritative cash balances. */
@RestController
@RequestMapping("/v1/pots/{potId}/cash-balance")
public class BalanceController {

    private final ViewBalanceQuery viewBalance;

    /**
     * Creates the controller.
     *
     * @param viewBalance query that reads balances
     */
    public BalanceController(ViewBalanceQuery viewBalance) {
        this.viewBalance = viewBalance;
    }

    /**
     * Returns the uninvested cash of a pot.
     *
     * @param potId pot to read
     * @param currency ISO 4217 code, GBP by default
     * @return the balance; zero for a pot that has never held cash
     */
    @GetMapping
    public BalanceResponse cashBalance(@PathVariable UUID potId, @RequestParam(defaultValue = "GBP") String currency) {
        Money balance = viewBalance.balance(LedgerAccountRef.potCash(potId, Currency.getInstance(currency)));
        return new BalanceResponse(potId, balance.toDecimal().toPlainString(), balance.currency().getCurrencyCode());
    }

    /**
     * A balance as returned by the API.
     *
     * @param potId pot the balance belongs to
     * @param amount decimal amount as a string
     * @param currency ISO 4217 code
     */
    public record BalanceResponse(UUID potId, String amount, String currency) {
    }
}
