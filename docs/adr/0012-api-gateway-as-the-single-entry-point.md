# ADR-0012: One API gateway in front of the services

Status: Accepted

## Context

A client app needs accounts and deposits from the account service, payment status and balances
from the ledger service, orders from the dealing service and the portfolio from the portfolio
service. Each runs at its own address. Without anything in between, the app has to know four
addresses, every service is exposed whole (including endpoints meant for other systems, such
as the bank webhook), and anything every request needs, like authentication, has to be built
four times.

## Options considered

1. **The app calls each service directly.** Nothing to build. The app is coupled to how the
   backend is split, and moving an endpoint between services breaks released apps.
2. **A backend for frontend** that calls the services and builds responses shaped for the
   screens. Fewest round trips for the app, but it is a new service with its own logic, tests
   and release cycle, and it has to change whenever a screen does.
3. **An API gateway that only routes.** One address, a list of public paths, no logic.

## Decision

Option 3, with Spring Cloud Gateway Server MVC. It runs on the servlet stack like every other
service here, so there is one programming model in the repository.

- Routes are declared in `application.yml`, one per public path pattern, each pointing at the
  owning service.
- The list is an allow-list. A path that is not on it answers 404 at the gateway, so the bank
  webhook and the dealing window endpoint stay internal.
- Requests are forwarded unchanged. The `Idempotency-Key` header and the `ProblemDetail`
  error bodies of the services pass straight through.
- The route to the bank stand-in's sandbox exists for local demos only. A real bank is reached
  by the customer directly.

## Consequences

- The app is configured with one base URL and does not change when an endpoint moves.
- There is one place to add authentication, rate limiting and request logging later.
- Every call makes one more network hop and the gateway is a single point of failure, so in
  production it has to run with several replicas.
- The gateway does not join data from several services. A screen that needs both a pot and
  its portfolio makes two calls. If that becomes a problem, the read model in the portfolio
  service is the place to add the missing data, not the gateway.
