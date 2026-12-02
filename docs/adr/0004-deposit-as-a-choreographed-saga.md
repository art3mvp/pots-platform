# ADR-0004: Run a deposit as a choreographed saga with compensation

Status: Accepted

## Context

A deposit touches three things that cannot share one transaction: the account service (ISA
allowance), the customer's bank (the payment) and the ledger (the money). Each step can fail
after an earlier one has succeeded. The customer must never lose allowance for a payment that
did not happen, and money must never appear without a payment.

## Options considered

1. **Distributed transaction (two-phase commit).** The bank is an external HTTP API and Kafka
   does not take part in XA, so this is not available, and it would couple the availability of
   every participant.
2. **Orchestrated saga.** A central coordinator tells each service what to do and tracks the
   state. Easy to see the whole flow in one place, but it adds a component, and every new step
   goes through it.
3. **Choreographed saga.** Each service reacts to the previous service's event and publishes
   its own. No coordinator.

## Decision

Use a choreographed saga (option 3) with three events:

- `DepositRequested`: the account service has reserved the allowance.
- `DepositSettled`: the ledger has the money and has posted the journal.
- `DepositFailed`: the payment will not happen. The account service **compensates** by
  releasing the reserved allowance.

The allowance is reserved first, because it is the step that is cheap to undo. The ledger
journal is posted last, only after the bank confirmed, so it never has to be undone.

## Consequences

- No coordinator to build or operate; each service stays independently deployable.
- The flow is not written down in one place in the code. This ADR, the event Javadoc and the
  end-to-end scenarios are the description.
- A deposit is `REQUESTED` for a while. Clients poll or are notified; the API answers 202.
- A saga that never finishes would hold allowance forever, so the ledger expires consents that
  are not authorised in time and publishes `DepositFailed`.
- With three steps choreography is easy to follow. If the flow grows (refunds, partial
  settlement, several payment methods) an orchestrator becomes the better choice.
