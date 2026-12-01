# ADR-0002: MySQL for the ledger and orders, DynamoDB for the portfolio read model

Status: Accepted

## Context

The platform has two very different kinds of data. The ledger and dealing orders are the
source of truth for money: they need multi-row transactions, constraints and ad-hoc queries for
reconciliation. The portfolio screen is read far more often than it changes and is always
fetched the same way: "everything for this account".

## Options considered

1. **MySQL for everything.** One technology, but the portfolio view becomes joins across data
   owned by several services, or a shared database.
2. **DynamoDB for everything.** Scales well, but a double-entry ledger needs constraints and
   balanced multi-row writes, and finance teams need queries nobody predicted.
3. **MySQL (Aurora-compatible) for writes, DynamoDB for the read model**, fed by events.

## Decision

Option 3. The ledger, accounts and dealing orders live in MySQL. The portfolio service keeps a
DynamoDB single-table read model built from Kafka events.

## Consequences

- Money invariants are enforced by the database: unique idempotency keys, foreign keys,
  balanced journals inside one transaction.
- The portfolio view is eventually consistent, usually by well under a second. Anything that
  needs the exact balance (for example, checking cash before dealing) asks the ledger, never
  the read model.
- The read model can be dropped and rebuilt by replaying events.
- Two datastores to run. Locally this is MySQL in Docker and DynamoDB on LocalStack.
