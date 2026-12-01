# ADR-0001: Publish events through a transactional outbox with a polling relay

Status: Accepted

## Context

The ledger and dealing services change their own database and must also tell other services
what happened, through Kafka. Writing to the database and to Kafka are two separate
operations. If the service crashes between them, either the event is lost (money moved, nobody
told) or an event is published for a change that was rolled back. This is the dual-write
problem, and for money neither outcome is acceptable.

## Options considered

1. **Publish to Kafka inside the request, after commit.** Simple, but a crash after the commit
   loses the event for good.
2. **Kafka transactions spanning the database.** Kafka transactions do not cover MySQL, so this
   does not solve the problem.
3. **Transactional outbox with a polling relay.** The service writes the event to an `outbox`
   table in the same database transaction as the state change. A small relay reads unpublished
   rows and sends them to Kafka.
4. **Transactional outbox with change data capture (Debezium).** Same table, but the rows are
   read from the MySQL binlog instead of by polling.

## Decision

Use the outbox (option 3) with a polling relay inside each service.

## Consequences

- An event is published if and only if its state change committed.
- Delivery is at least once: the relay can crash after sending and before marking the row, and
  will send it again. Every consumer must therefore be idempotent.
- Polling adds a small delay (the poll interval) and a little database load.
- Order is preserved per aggregate because rows are read in insert order and sent with the
  aggregate id as the Kafka key.
- Moving to Debezium later only replaces the relay. The table and the events stay the same,
  so this decision is cheap to revisit when volume grows.
