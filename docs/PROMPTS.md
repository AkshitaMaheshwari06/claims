# Prompts

The actual prompts used, kept because the brief asks for them and because the shape of a prompt
is most of what determines whether the output needs rewriting.

## The pattern

Every prompt in this build follows the same four-part structure:

1. **Context** — what exists already and what the constraints are.
2. **Task** — one thing, narrowly scoped.
3. **Constraints** — what must be true of the output, stated as rules not preferences.
4. **Anti-goals** — what I do *not* want, named explicitly.

The anti-goals section does the heavy lifting. Without it, a model reaches for the most common
solution in its training data, which for "claims system" is a CRUD app with a `String status`.

## Standing context (given once, referenced after)

```
Project: Chubb APAC claims platform. Java 21 / Spring Boot 3.3, Angular 18.
Architecture: hexagonal. domain/ has no framework imports at all. application/ declares
outbound ports. adapter/ implements them.
Domain: Claim is the aggregate root. Its lifecycle is the core business logic.
Money always carries a currency - six APAC markets.
Time is injected as java.time.Clock, never Instant.now().
Tests: JUnit 5 + AssertJ. Test names state the business rule, not the method name.
```

## 1 — Domain model

```
Write the Claim aggregate.

Constraints:
- Zero Spring or JPA imports in this class.
- Status transitions go through one private method that consults an explicit transition
  table on the ClaimStatus enum. No public setter for status.
- Every mutating method takes a Clock parameter.
- The aggregate records domain events into a private list; it does not publish them.
  Expose drainPendingEvents() which returns and clears.
- Money is a value type with a mandatory currency and a same-currency check.

Anti-goals:
- Do not give me a JPA entity with annotations.
- Do not put validation in a service layer; it belongs in the aggregate.
- Do not use Instant.now() anywhere.
- Do not book the claimant's loss estimate as the opening reserve.
```

## 2 — Tests (written before the implementation for the lifecycle rules)

```
Write the test class for the Claim lifecycle first. I will implement against it.

Cover, one test per rule:
- submission starts SUBMITTED with a zero reserve
- the full happy path through to SETTLED
- settling without approval is refused
- assigning before triage is refused
- triaging twice is refused
- reopening a settled claim is refused
- approving zero is refused
- rejecting without a reason is refused
- rejection and settlement both release the reserve
- INFO_REQUESTED keeps exposure but is not "waiting on us"

Constraints:
- @Nested classes grouped by behaviour, @DisplayName in business language.
- AssertJ only.
- Use a fixed Clock.
- Every non-obvious assertion gets a one-line comment saying why the rule exists,
  not what the line does.

Anti-goals:
- No mocks. This class has no dependencies.
- No test that only exercises getters.
- Do not test the happy path five times with different numbers.
```

## 3 — Application layer

```
Write ClaimApplicationService.

Constraints:
- Constructor injection of the ports and a Clock. No field injection.
- Every mutation: load, mutate, save, drain-and-publish. In that order.
- Claimant-facing methods check ownership and throw ClaimAccessDeniedException.
- @Transactional on mutations, @Transactional(readOnly = true) on reads.

Anti-goals:
- No conditional logic about claim state in this class. If you find yourself writing
  `if (claim.getStatus() == ...)`, the rule belongs in the aggregate.
- Do not catch domain exceptions here; the web layer maps them.
```

## 4 — Fakes, after rejecting the mock-based tests

```
Replace the Mockito mocks in the application-service tests with hand-written fakes.

Why: `when(repo.save(any())).thenReturn(claim)` passes whether or not the service saves
anything. I want "save then read it back" to be a real assertion.

Write InMemoryClaimRepository backed by a LinkedHashMap, implementing the port faithfully
including the ordering each query method promises.
```

## 5 — Messaging

```
Publish domain events via a transactional outbox.

Constraints:
- OutboxDomainEventPublisher implements DomainEventPublisher and writes rows. It runs
  inside the caller's transaction; do not open a new one.
- One Kafka topic for the whole lifecycle, keyed by claim id.
- The relay is @ConditionalOnProperty(claims.kafka.enabled) so the app starts with no broker.
- Mark a row published only after the send returns.

Anti-goals:
- Do not call kafkaTemplate.send() from the application service.
- Do not create one topic per event type.
- Do not swallow serialisation failures.
```

## 6 — Frontend

```
Angular 18, standalone components, signals. Two lazy-loaded route trees behind a role guard.

Constraints:
- The assessment screen renders its available actions from `allowedTransitions` on the
  claim detail response.
- All HTTP goes through one ClaimsApiService. No component builds a URL.
- Identity headers are added by an interceptor, not per call site.

Anti-goals:
- Do not implement the claim state machine in TypeScript.
- Do not add NgRx.
- Do not share components between the claimant and staff trees.
- Do not describe the route guard as security in comments; the server enforces access.
```

## 7 — Review prompts (run against the finished code)

These were as useful as the generation prompts:

```
Read Claim.java and ClaimApplicationService.java. Where has business logic leaked out of
the aggregate into the service? Quote the lines.
```

```
List every place in this codebase where a failure would be silent - where something goes
wrong and neither a user nor a log would show it.
```

```
I am going to be asked "why not microservices?" and "why not CQRS?" by a hiring panel.
Argue the opposite of what I built, as strongly as you can. Where is my reasoning weakest?
```

The last one changed ADR-004: the first draft justified skipping the read model on time alone,
which is a weak answer. The stronger version names the seam, the migration path, and the
measurable trigger that would change the decision.
