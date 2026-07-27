# Testing

## Running the tests

```bash
# Backend - fast loop, no coverage gate
cd backend && mvn test

# Backend - full build with the coverage gate CI enforces
cd backend && mvn verify

# Coverage report (open in a browser)
open backend/target/site/jacoco/index.html

# Frontend - single run, headless
cd frontend && npm test

# Frontend - watch mode while developing
cd frontend && npm run test:watch

# Frontend coverage
cd frontend && npm run test:coverage   # report in frontend/coverage/
```

**Use JDK 21.** This is not a preference — `mvn -version` must report 21.

The build targets Java 21 and pins its test tooling to versions that support it. JaCoCo
instruments bytecode and Mockito rewrites classes at load time, so both are tied to specific
class-file versions; run the build on a newer JDK and instrumentation fails before a single test
executes. The error names the class file version, not the JDK, which makes it easy to misread as
a code problem. It is not — it is a toolchain mismatch, and the fix is `JAVA_HOME`.

Maven 3.9+ is also required. To avoid depending on what is installed on a reviewer's
machine, generate the wrapper once and commit it:

```bash
cd backend && mvn -N wrapper:wrapper && git add mvnw mvnw.cmd .mvn && git commit -m "chore: add maven wrapper"
```

After that `./mvnw test` works with no local Maven install. The frontend tests need Chrome or
Chromium on the PATH; set `CHROME_BIN=$(which chromium)` if the launcher cannot find it.

## The shape of the suite, and why

Four layers, each testing something the others structurally cannot:

| Layer | What it proves | Cost |
|---|---|---|
| **Domain unit tests** — `ClaimTest`, `ClaimStatusTest`, `MoneyTest`, `IncidentDetailsTest` | Every business rule, including every refusal. No Spring, no database. | Milliseconds |
| **Application tests** — `ClaimApplicationServiceTest`, `ClaimReportingServiceTest` | Orchestration and access control, against hand-written fakes. | Milliseconds |
| **Slice tests** — `@WebMvcTest`, `@DataJpaTest` | HTTP contract (status codes, headers, validation, error mapping) and the JPA mapping. | ~1s each |
| **One integration test** — `ClaimLifecycleIntegrationTest` | That the pieces are connected: HTTP → aggregate → JPA → outbox → HTTP. | ~5s |

The ratio is deliberate. Most bugs in a system like this are lifecycle-rule bugs, and those are
cheapest to catch in the fastest layer. The single end-to-end test exists to catch the one class
of failure the others cannot see — a wiring mistake — not to re-test the rules.

## Fakes, not mocks, for the ports

`InMemoryClaimRepository` and `RecordingEventPublisher` are hand-written, roughly forty lines each.

A Mockito mock would make `assertThat(service.getById(id))` pass whether or not the service
actually saved anything, because a stubbed `save` returns whatever it was told to. The fake
stores, so save-then-read-back is a real assertion. It also implements the ordering each query
method promises, which is where a subtle queue bug would otherwise hide.

## The coverage gate

JaCoCo, bound to `verify` rather than `test` — so the red-green-refactor loop stays fast and CI
still fails on a regression.

- **Line coverage: 90% minimum**
- **Branch coverage: 80% minimum**

Excluded from the rule, with reasons in `pom.xml`:

- `ClaimsPlatformApplication` — a `main` method. A test asserting it runs proves nothing the
  context-load test does not already prove.
- `config/**` — Spring wiring, exercised by the context-load test. Asserting on `@Bean` methods
  measures the framework, not our logic.
- `dto/**` — records with generated accessors, covered transitively by the controller tests.

Everything else — domain, application, adapters — is held to the rule.

**A note on the number.** 90% is a floor that catches regressions, not a claim of correctness.
100% is achievable here by testing accessors, and it would make the suite worse: it inflates the
number while diluting the signal, so a real gap no longer stands out. What matters more than the
percentage is that **every refusal path in the domain has a test** — those are the rules, and the
happy path is just the rules not firing.

## Frontend tests

Karma + Jasmine.

- `claims-api.service.spec.ts` — the exact URLs, verbs, bodies and headers the backend expects.
  This is the guard against the hand-written models drifting from the API (ADR-005).
- `user-context.interceptor.spec.ts` — identity is attached to API calls and to nothing else.
- `session.service.spec.ts` — including a corrupt `localStorage` entry, which must not white-screen
  the shell.
- `role.guard.spec.ts` — each audience is redirected away from the other's routes.
- `assess-claim.component.spec.ts` — the actions offered come from the server's
  `allowedTransitions`, and a 409 surfaces the server's message to the officer.

## What a green run looks like

```
[INFO] Tests run: 131, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS
```

**Skipped must be zero.** A skipped test is a test that is not protecting anything, and
`@Disabled` on a failing test converts a visible failure into an invisible one. If a test cannot
run, either the code or the test is wrong and the fix belongs in one of them.

## Known gaps

Stated rather than hidden:

- **H2, not PostgreSQL.** H2 in PostgreSQL mode is close, not identical. Testcontainers against a
  real PostgreSQL is the next step; dialect differences are exactly what H2 hides.
- **No concurrency test for the optimistic lock.** `@Version` is in place and the adapter is
  written to make it fire, but "two officers, one claim, one winner" is untested.
- **No consumer-side idempotency test.** Delivery is at-least-once by design and there is no
  consumer yet to replay against.
- **No end-to-end browser test.** The tiers are tested separately; nothing exercises Angular
  against a running backend.
