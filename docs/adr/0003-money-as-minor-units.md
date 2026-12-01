# ADR-0003: Represent money as long minor units plus an ISO 4217 currency

Status: Accepted

## Context

Binary floating point cannot represent most decimal fractions, so `0.1 + 0.2` is not `0.3` in
`double`. In a ledger, tiny errors add up and reconciliation breaks. We also want to support
more than one currency later, and currencies have different numbers of decimals (GBP 2, JPY 0,
KWD 3).

## Options considered

1. **`double`.** Rejected: inexact.
2. **`BigDecimal` everywhere.** Exact, but scale mistakes are easy (`10.5` vs `10.50` are not
   `equals`), and it is heavier to store and compare.
3. **`long` minor units plus currency**, wrapped in a `Money` type.

## Decision

Option 3. Amounts are stored and sent as a whole number of minor units with a currency code.
`BigDecimal` is used only at the edges (parsing input, applying a rate) with an explicit
rounding mode chosen by the business rule.

## Consequences

- Addition and subtraction are exact, and columns are plain `BIGINT`.
- Mixing currencies throws instead of producing a wrong number.
- Splitting an amount uses `Money.allocate`, which hands out the remainder so no penny is lost.
- Quantities of fund units are not money and need more decimals; they get their own type.
- A `long` holds about 92 quadrillion pounds in pence, far beyond any realistic balance.
