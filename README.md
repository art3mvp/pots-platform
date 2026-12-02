# Pots platform

An event-driven backend for a goal-based investing app. Customers open an investment account
(a UK Stocks and Shares ISA or a General Investment Account), split their money into **pots**
with a goal each, and the platform invests every pot into a model portfolio of ETFs.

It is a learning and portfolio project: small enough to read in an afternoon, but built with
the patterns a real money-handling system needs.

## What it shows

| Topic | Where |
| --- | --- |
| Java 21, Spring Boot 4, hexagonal architecture | every service under `services/` |
| Exact money arithmetic | `libs/money` |
| Kafka, transactional outbox, idempotent consumers, DLQs | ledger and dealing services (in progress) |
| MySQL for writes, DynamoDB read model | ledger, portfolio services (in progress) |
| FIX protocol to a broker | `services/fake-broker` (FIX 4.4 acceptor, QuickFIX/J); dealing service (in progress) |
| Open Banking (PSD2) payment initiation | `services/fake-bank` (consent, authorisation, payment, signed webhooks); funding flow in the ledger (in progress) |
| Architecture decision records | `docs/adr/` |
| Tests: JUnit 5, Testcontainers, ArchUnit, Karate | each module and `e2e-tests` (in progress) |

## Run it

Requirements: JDK 21 and Docker.

```bash
docker compose -f deploy/docker-compose.yml up -d   # Kafka, MySQL, LocalStack, Prometheus, Grafana
./mvnw verify                                       # compile and run the tests
```

## Layout

```
libs/money        money value type (no framework)
services/         one Spring Boot application per bounded context
services/fake-bank  stand-in for a bank's Open Banking API, used locally and in tests
services/fake-broker  stand-in for an executing broker, accepts orders over FIX 4.4
deploy/           docker-compose and Kubernetes manifests
docs/adr/         architecture decision records
```

## Status

Work in progress. See `docs/adr/` for the decisions taken so far.

## AI usage

This project was built with the help of an AI coding assistant. Every change is compiled,
tested and reviewed before it is committed, and design decisions are written down as ADRs so
they can be challenged.
