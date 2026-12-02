package dev.pots.portfolio.adapter.in.rest;

import dev.pots.money.Money;
import dev.pots.portfolio.application.port.in.ViewPortfolioQuery;
import dev.pots.portfolio.domain.Holding;
import dev.pots.portfolio.domain.Portfolio;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** REST API of the portfolio read model. */
@RestController
@RequestMapping("/v1/pots/{potId}/portfolio")
public class PortfolioController {

    private final ViewPortfolioQuery viewPortfolio;

    /**
     * Creates the controller.
     *
     * @param viewPortfolio query that reads portfolios
     */
    public PortfolioController(ViewPortfolioQuery viewPortfolio) {
        this.viewPortfolio = viewPortfolio;
    }

    /**
     * Returns what a pot holds. A pot nobody has heard of yet returns an empty portfolio rather
     * than 404: this service cannot tell "does not exist" from "no events yet".
     *
     * @param potId the pot
     * @return cash and holdings
     */
    @GetMapping
    public PortfolioResponse portfolio(@PathVariable UUID potId) {
        Portfolio portfolio = viewPortfolio.portfolio(potId);
        return new PortfolioResponse(
                portfolio.potId(),
                portfolio.cash().stream().map(MoneyDto::from).toList(),
                portfolio.holdings().stream().map(HoldingDto::from).toList());
    }

    /**
     * A portfolio as returned by the API.
     *
     * @param potId the pot
     * @param cash one balance per currency
     * @param holdings one entry per instrument
     */
    public record PortfolioResponse(UUID potId, List<MoneyDto> cash, List<HoldingDto> holdings) {
    }

    /**
     * An amount of money.
     *
     * @param amount decimal amount as a string
     * @param currency ISO 4217 code
     */
    public record MoneyDto(String amount, String currency) {

        static MoneyDto from(Money money) {
            return new MoneyDto(money.toDecimal().toPlainString(), money.currency().getCurrencyCode());
        }
    }

    /**
     * A holding as returned by the API.
     *
     * @param isin instrument
     * @param quantity units held, as a decimal string
     * @param lastPrice price of the last trade, as a decimal string
     * @param value quantity times last price
     */
    public record HoldingDto(String isin, String quantity, String lastPrice, MoneyDto value) {

        static HoldingDto from(Holding holding) {
            return new HoldingDto(holding.isin(), holding.quantity().stripTrailingZeros().toPlainString(),
                    holding.lastPrice().toPlainString(), MoneyDto.from(holding.value()));
        }
    }
}
