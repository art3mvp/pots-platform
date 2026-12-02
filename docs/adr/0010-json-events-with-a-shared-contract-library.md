# ADR-0010: JSON events with a shared contract library, Avro later

Status: Accepted

## Context

Services exchange events over Kafka. Producers and consumers are deployed independently, so
the format has to allow one side to change without breaking the other.

## Options considered

1. **JSON, each service with its own classes.** No coupling at build time, and no protection
   either: a renamed field fails at runtime.
2. **JSON with a shared library of event records.** One definition, compiled into every
   service; readable on the wire.
3. **Avro with a schema registry.** Compact, and the registry rejects an incompatible schema
   before it is deployed.

## Decision

Option 2 for now: event records live in `libs/events`, travel as JSON, and carry their type and
id in Kafka headers. Rules for changing them:

- Only add optional fields; never rename, remove or change the type of a field.
- Consumers ignore fields and event types they do not know.
- Decimal values travel as text; money as minor units plus currency.

## Consequences

- Events can be read with any Kafka tool, which helps while learning and debugging.
- Compatibility depends on discipline and review, not on a tool.
- The shared library couples services at build time. It must stay a pure contract: records and
  constants, no behaviour.
- Moving to Avro with a schema registry (option 3) is the planned next step. It replaces the
  rules above with an enforced compatibility mode and makes messages smaller. The headers and
  the topic layout stay the same.
