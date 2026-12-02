# ADR-0011: Apply each event once to the read model with a conditional transaction

Status: Accepted

## Context

The portfolio read model is built from Kafka events and stored in DynamoDB. Kafka delivers at
least once, so the same event can arrive twice. The SQL services detect that with a
`processed_event` row written in the same database transaction as the effect. The read model
has no SQL database.

## Options considered

1. **Make every update naturally idempotent** (store absolute values). Not possible here: the
   events carry changes ("10 units bought"), not totals.
2. **Read, check, write.** Look up whether the event was applied, then update. Two consumers,
   or a retry at the wrong moment, can both pass the check.
3. **One `TransactWriteItems`** that puts an event marker on the condition that it does not
   exist, together with the updates.

## Decision

Option 3. Each event is applied with a single transaction:

- `Put` of `EVENT#<eventId>` with `attribute_not_exists(pk)`;
- `Update ... ADD` for the cash and holding items of the pot.

If the marker exists the whole transaction is cancelled and the event is treated as a
duplicate. Markers have a time-to-live of a week.

The table uses one partition per pot (`POT#<potId>`), with cash and holdings as items, so the
portfolio is read with one `Query`.

## Consequences

- An event changes the read model exactly once, even with concurrent consumers.
- Updates are server-side additions, so there is no lost update and no need for locking.
- A transaction costs twice the write capacity of plain writes. Acceptable at this volume.
- A redelivery that arrives after the marker expired would be applied again. A week is far
  longer than Kafka redelivers within, but a deliberate replay of older events needs the
  markers kept or the read model rebuilt from scratch.
- A transaction is limited to 100 items, far above the three used here.
