# Project context for AI tools

## What this is

Claims platform for Chubb APAC — motor and property, six markets. Claimants report incidents and
track them; claims officers triage, assess and decide; managers watch outstanding liability
exposure and team workload. Java 21 / Spring Boot 3.3 backend, Angular 18 frontend, hexagonal
architecture.

## The rules

They live in **[`.github/copilot-instructions.md`](.github/copilot-instructions.md)** — one file,
so there is one place to change them and no chance of two AI tools being told different things.
Read it before suggesting or writing anything here.

## Read these first

| File | Why |
|---|---|
| `docs/ARCHITECTURE.md` | The domain model and the request/event paths |
| `docs/adr/` | Seven decisions with their costs and reversal triggers |
| `backend/.../domain/ClaimStatus.java` | The entire claim lifecycle, in one enum |
| `backend/.../domain/Claim.java` | Every business rule |

`ClaimStatus` and `Claim` together are about 350 lines and contain the whole business domain.
Reading them is faster than inferring the rules from the controllers.

## Adding a lifecycle state

The compiler and the tests find most of it, but in order:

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

**Use JDK 21.** The build targets 21 and the test tooling (JaCoCo, Mockito) is pinned to versions
that support it. Newer JDKs will fail instrumentation before any test runs.

## Deliberate gaps

Decisions, documented in the ADRs. Do not "fix" them without reading the reasoning:

- No real authentication — headers stand in for a gateway JWT (ADR-006). Server-side ownership
  checks are real.
- No Kafka-fed read model — the seam exists, the projection does not (ADR-004).
- Hand-written TypeScript models rather than generated (ADR-005).
- H2 rather than Testcontainers in tests — known gap, listed in `docs/TESTING.md`.
