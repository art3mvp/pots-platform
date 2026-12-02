package dev.pots.account.application.port.in;

import dev.pots.account.domain.IsaAllowanceUsage;
import java.util.UUID;

/** Inbound port: reads how much ISA allowance an account has left in the current tax year. */
public interface ViewIsaAllowanceQuery {

    /**
     * Returns the allowance usage of an ISA for the current tax year.
     *
     * @param accountId ISA account
     * @return limit, amount used and tax year
     * @throws dev.pots.account.domain.AccountNotFoundException if the account does not exist
     * @throws dev.pots.account.domain.NoIsaAllowanceException if the account is not an ISA
     */
    IsaAllowanceUsage isaAllowance(UUID accountId);
}
