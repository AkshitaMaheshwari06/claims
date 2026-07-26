# Chubb APAC Claims Platform

Claim lodgement, assessment and reporting for motor and property claims. Built for the Chubb APAC
senior/lead engineer take-home assessment.

- **Backend:** Java 21, Spring Boot 3.3, hexagonal architecture, H2 by default (PostgreSQL profile
  included), Kafka via a transactional outbox
- **Frontend:** Angular 18, standalone components and signals, one application serving both
  claimants and claims staff

---

## Run it

Two terminals. Nothing else needs to be installed or started — no Docker, no database server, no
Kafka broker.

```bash
# Terminal 1 - API on http://localhost:8080
cd backend
mvn spring-boot:run

# Terminal 2 - UI on http://localhost:4200
cd frontend
npm install
npm start
```

Open <http://localhost:4200>. The header has a role switcher standing in for sign-in
(see [ADR-006](docs/adr/ADR-006-authentication-deferred.md)) — switch between **Anita (claimant)**
and **Dan (claims officer)**. Three demo claims at different lifecycle stages are seeded on
startup.

Useful URLs while it is running:

| | |
|---|---|
| Swagger UI | <http://localhost:8080/swagger-ui.html> |
| OpenAPI document | <http://localhost:8080/v3/api-docs> |
| H2 console | <http://localhost:8080/h2-console> (JDBC URL `jdbc:h2:mem:claims`, user `sa`, no password) |
| Health | <http://localhost:8080/actuator/health> |

### With real infrastructure

```bash
docker compose up -d                                  # PostgreSQL + Kafka
cd backend && mvn -Ppostgres spring-boot:run
```

The write path is identical either way — events always reach the outbox. The `postgres` profile
switches the datastore and turns the Kafka relay on.

## Test it

```bash
cd backend && mvn verify     # tests plus the 90% line / 80% branch coverage gate
cd frontend && npm test      # headless Karma run
```

Full detail, including what is deliberately not tested: **[docs/TESTING.md](docs/TESTING.md)**.

## Read it

Start here, in this order:

| Document | What it covers |
|---|---|
| **[docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)** | The domain model, the layers, the request and event paths |
| **[docs/adr/](docs/adr/)** | Seven decisions, each with its cost and what would reverse it |
| **[docs/AI_JOURNAL.md](docs/AI_JOURNAL.md)** | What I asked the AI, what I accepted, what I overrode |
| **[docs/PROMPTS.md](docs/PROMPTS.md)** | The prompts themselves |
| **[docs/TESTING.md](docs/TESTING.md)** | Test strategy, coverage policy, known gaps |
| **[docs/WALKTHROUGH.md](docs/WALKTHROUGH.md)** | Presentation notes and answers to the likely panel questions |
| **[docs/SETUP_GUIDE.md](docs/SETUP_GUIDE.md)** | VS Code, Git, GitHub and Copilot, start to finish |

## The one-paragraph version

A claim is an aggregate whose lifecycle is an explicit state machine, and every rule about that
lifecycle lives in one class with no framework imports — so the rules are testable in
milliseconds and cannot be bypassed. Everything a user waits on is REST; everything that happens
as a consequence is a domain event, written to a transactional outbox in the same transaction as
the state change and relayed to Kafka. Reporting reads the write model today, with the seam for a
projection already in place and a named trigger for building it. One Angular application serves
both audiences through two lazy-loaded route trees, and the assessment screen renders its actions
from the server's `allowedTransitions` rather than keeping a second copy of the state machine in
TypeScript.

## What I did not build, and why

Every one of these was a decision, not an oversight — the reasoning is in the ADRs:

- **Microservices** — no independent scaling profile, and the claim lifecycle is one consistency
  boundary ([ADR-001](docs/adr/ADR-001-modular-monolith.md))
- **A Kafka-fed read model** — the seam is built, the projection is not justified by a volume I
  have not measured ([ADR-004](docs/adr/ADR-004-reporting-off-the-write-model.md))
- **Real authentication** — headers stand in for the gateway's JWT; server-side ownership checks
  are real and enforced ([ADR-006](docs/adr/ADR-006-authentication-deferred.md))
- **Generated TypeScript models** — hand-written, with API specs guarding against drift
  ([ADR-005](docs/adr/ADR-005-openapi-as-the-contract.md))
- **Document upload, payments, policy validation, notifications** — out of scope for the time box;
  the events the last two would consume are already published

## Layout

```
backend/
  src/main/java/com/chubb/claims/
    domain/          Claim aggregate, ClaimStatus state machine, Money — no framework imports
    application/     Use cases, outbound ports, reporting
    adapter/in/web/  REST controllers, DTOs, exception mapping
    adapter/out/     JPA persistence, transactional outbox, Kafka relay
    config/          Clock, CORS, OpenAPI, demo data
  src/test/java/     Domain unit tests, fakes, slice tests, one end-to-end test
frontend/
  src/app/core/      API client, session, interceptor, guard, models
  src/app/features/  claimant/ and staff/ route trees
docs/                Architecture, ADRs, AI journal, prompts, testing, walkthrough notes
```
