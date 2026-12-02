# ADR-0005: Execute customer orders once a day as bulk orders

Status: Accepted

## Context

Customers of a managed investing product do not trade actively. They pay in, and the platform
buys or sells ETF units for their pots. Sending every small order to the broker on its own is
expensive (a fee per order) and gives customers different prices for the same instrument on the
same day.

## Options considered

1. **Send each order immediately.** Simple and fast for the customer, but costly and unequal.
2. **One dealing window per day.** Collect orders until a cut-off, add them up per instrument
   and side, send one bulk order each, and share the fill.
3. **Several windows per day.** Same idea, shorter wait, more operational work.

## Decision

One window per working day, closing at 14:00 London time (option 2).

- An order is assigned its dealing date when it is accepted: before the cut-off on a working
  day it deals that day, otherwise the next working day.
- Closing a window aggregates the accepted orders in one database transaction. The bulk
  quantity is computed from exactly the orders that were claimed.
- Sending is separate from aggregating. A bulk order is marked sent only after the send, and
  one that was not sent goes out on the next run. Its id is the FIX `ClOrdID`, which the broker
  refuses to accept twice.
- Every customer order in a bulk order gets the bulk order's price.

## Consequences

- One order and one price per instrument, side and day.
- A customer waits up to a day (longer over a weekend) for execution.
- The cut-off is defined in local time, so it has to be computed with a time zone, not in UTC.
- Each customer amount is rounded on its own; the few pence of difference to the bulk total
  belong to the firm's own account. Not modelled yet.
- Buys and sells of the same instrument are sent separately. Netting them internally would
  save more cost and is a possible next step, with its own fairness questions.
- Bank holidays are ignored for now.
