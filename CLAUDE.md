# Project context

Read this before making changes. It states the invariants that are expensive to rediscover.

## What this is

Claims platform for Chubb APAC — motor and property, six markets. Claimants report incidents and
track them; claims officers triage, assess and decide; managers watch outstanding liability
exposure and team workload.

Java 21 / Spring Boot 3.3 backend, Angular 18 frontend, hexagonal architecture.

## Read these first

| File | Why |
|---|---|
| `docs/ARCHITECTURE.md` | The domain model and the request/event paths |
| `docs/adr/` | Seven decisions with their costs and reversal triggers |
| `backend/src/main/java/com/chubb/claims/domain/ClaimStatus.java` | The entire claim lifecycle, in one enum |
| `backend/src/main/java/com/chubb/claims/domain/Claim.java` | Every business rule |

`ClaimStatus` and `Claim` together are about 350 lines and contain the whole business domain.
Reading them is faster than inferring the rules from the controllers.

## Invariants — do not break these

1. **`domain/` has no framework imports.** This is what makes the business-rule suite run in
   milliseconds with no container. It is load-bearing, not stylistic.
2. **Only `Claim` changes a claim's status,** through `transitionTo` and the transition table.
3. **Money always carries a currency.** Never a bare `BigDecimal`.
4. **Time is an injected `Clock`.**
5. **Events go through the outbox,** in the caller's transaction. Never `kafkaTemplate.send()`
   from a service.
6. **The application service contains no claim-state conditionals.** If you are writing
   `if (claim.status() == ...)` there, the rule belongs in the aggregate.
7. **The frontend does not duplicate the state machine.** It renders `allowedTransitions`.

## Adding a lifecycle state

The compiler and the tests will find most of it, but in order:

1. Add the constant to `ClaimStatus` **and its row in the transition table** — `ClaimStatusTest`
   fails if you forget the second part.
2. Add the transition method to `Claim` plus a matching `ClaimEvent` record.
3. Write the refusal tests before the implementation. They are the specification.
4. Check `isTerminal()` / `isOpenWithOfficer()` — the repository adapter derives its query filters
   from these rather than hard-coding status lists, so exposure reporting follows automatically.
5. The Angular assessment screen needs no change: it renders whatever `allowedTransitions` returns.

## Running it

```bash
cd backend  && mvn spring-boot:run   # :8080, H2 in memory, no infrastructure needed
cd frontend && npm start             # :4200, proxies /api to :8080
cd backend  && mvn verify            # tests + 90% line / 80% branch coverage gate
cd frontend && npm test              # headless Karma
```

## Deliberate gaps

These are decisions, documented in the ADRs. Do not "fix" them without reading the reasoning:

- No real authentication — headers stand in for a gateway JWT (ADR-006). Server-side ownership
  checks are real.
- No Kafka-fed read model — the seam exists, the projection does not (ADR-004).
- Hand-written TypeScript models rather than generated (ADR-005).
- H2 rather than Testcontainers in tests — known gap, listed in `docs/TESTING.md`.
