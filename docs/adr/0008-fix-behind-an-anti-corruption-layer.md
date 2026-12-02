# ADR-0008: Talk to the broker over FIX, behind an anti-corruption layer

Status: Accepted

## Context

Brokers accept orders over FIX, a session-based protocol with its own vocabulary: tags,
message types, sequence numbers. If that vocabulary leaks into the dealing logic, the domain
becomes hard to read and hard to test, and changing broker or FIX version touches everything.

## Options considered

1. **Use FIX message classes throughout the service.** Least code, most coupling.
2. **Hide FIX behind ports.** The application speaks in bulk orders and outcomes; adapters
   translate to and from FIX.
3. **A separate gateway service that owns the FIX session.** Cleanest isolation, and the right
   choice when several services trade, but one more deployable.

## Decision

Option 2. Inside the dealing service:

- `BrokerGateway` (outbound port) is implemented by an adapter that builds `NewOrderSingle`.
- An inbound adapter receives `ExecutionReport`s and calls `HandleExecutionUseCase` with a
  bulk order id, a price and a currency.
- QuickFIX/J runs the session layer (logon, heartbeats, sequence numbers, resend).
- Prices are read as the decimal text from the wire, never through `double`.
- The bulk order id is the `ClOrdID`. The broker rejects a repeated one, and the inbound
  adapter ignores that specific rejection, which makes resending an order safe.

An architecture test forbids the domain and application packages from depending on adapters.

## Consequences

- The dealing logic is tested with a mock broker; the FIX adapters are tested against a fake
  broker over a real session.
- Swapping broker or protocol version is contained in two classes.
- The FIX session lives in the same process as the service, so the service is a single
  instance for now. Running several needs one session owner (option 3) or leader election.
- Sequence numbers are in memory and reset at logon. Production must persist them, and must
  store incoming reports before acknowledging them, so nothing is lost across a restart.
