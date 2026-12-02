package dev.pots.account.adapter.in.rest;

import dev.pots.account.adapter.in.rest.AccountController.MoneyDto;
import dev.pots.account.application.port.in.ViewIsaAllowanceQuery;
import dev.pots.account.domain.IsaAllowanceUsage;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** REST API for the ISA allowance of an account. */
@RestController
public class IsaAllowanceController {

    private final ViewIsaAllowanceQuery viewAllowance;

    /**
     * Creates the controller.
     *
     * @param viewAllowance query that reads the allowance
     */
    public IsaAllowanceController(ViewIsaAllowanceQuery viewAllowance) {
        this.viewAllowance = viewAllowance;
    }

    /**
     * Returns how much of this tax year's ISA allowance is used and how much is left, so a
     * client can show it before the customer types an amount instead of after a rejection.
     *
     * @param accountId ISA account
     * @return the allowance for the current tax year; 404 if the account is not an ISA
     */
    @GetMapping("/v1/accounts/{accountId}/isa-allowance")
    public IsaAllowanceResponse get(@PathVariable UUID accountId) {
        return IsaAllowanceResponse.from(viewAllowance.isaAllowance(accountId));
    }

    /**
     * The allowance as returned by the API.
     *
     * @param taxYear tax year the figures are for, for example {@code "2026/27"}
     * @param limit allowance for the whole tax year
     * @param used paid in or reserved so far, including deposits still waiting for the bank
     * @param remaining what may still be paid in
     */
    public record IsaAllowanceResponse(String taxYear, MoneyDto limit, MoneyDto used, MoneyDto remaining) {

        static IsaAllowanceResponse from(IsaAllowanceUsage usage) {
            return new IsaAllowanceResponse(usage.taxYear().toString(), MoneyDto.from(usage.limit()),
                    MoneyDto.from(usage.used()), MoneyDto.from(usage.remaining()));
        }
    }
}
