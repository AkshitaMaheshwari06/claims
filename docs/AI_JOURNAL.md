# AI working journal

A running log of what I asked the AI for, what I took, what I pushed back on, and what I threw
away. Not polished — written as I went.

> **How to read this:** entries are in the order they happened. "Overrode" entries are the ones
> worth reading; they are where the AI's default answer would have been wrong for this problem.

---

## 00 — Before writing any code

**Did not prompt for code first.** I spent the first block reading the brief and deciding what I
was actually building, because an AI given "build a claims platform" produces a CRUD app with a
`status` string field, and I would then have spent the rest of the time arguing with it.

Decided up front, before any generation:
- The Claim is the aggregate; its lifecycle is the core logic and belongs in one place.
- Backend gets the time, per the brief's explicit instruction. Frontend is thin and honest.
- Exposure reporting reads the write model; I would build the seam for a projection, not the
  projection.

Everything below was generated against those decisions rather than in place of them.

---

## 01 — Domain model

**Asked for:** a `Claim` aggregate with an explicit state machine, no framework annotations, an
injected `Clock`, and events collected rather than published.

**Accepted:** the shape of the aggregate and the transition-table approach in `ClaimStatus`.

**Overrode — status as a plain enum field.** The first version had `claim.setStatus(APPROVED)`
with validation in the service layer. That puts the lifecycle rules in whichever service method
happens to run, which means they get duplicated per endpoint and cannot be tested without Spring.
Moved every transition behind a private `transitionTo` that consults the table, and removed the
setter entirely. Illegal states are now unrepresentable rather than merely discouraged.

**Overrode — `Instant.now()` scattered through the aggregate.** Untestable, and time is a domain
input here (SLA clocks, claim ageing). `Clock` is now a parameter on every mutating method.

**Overrode — `BigDecimal` for money.** Six APAC markets. A bare `BigDecimal` makes an AUD + SGD
addition a silent wrong answer on a manager's dashboard. Introduced `Money` with a mandatory
currency and a same-currency check on every operation.

**Challenged — opening reserve.** The generated `submit()` booked the claimant's own loss estimate
as the reserve. That would overstate outstanding liability from the moment of submission, before
anyone has confirmed the policy is even in force. Changed to zero at submission; the reserve is
set at triage.

**Kept, after checking:** approval above the standing reserve raises the reserve first. I asked
for this explicitly rather than accepting it — otherwise exposure reports 9,000 on a claim we
have agreed to pay 15,000 on.

---

## 02 — Tests

**Asked for:** tests written before or alongside each behaviour, named after the business rule
rather than the method.

**Overrode — mocks in the application-service tests.** The generated tests used
`@Mock ClaimRepository` with `when(repo.save(any())).thenReturn(claim)`. Those pass whether or not
the service saves anything, because the stub returns the same object either way. Replaced with
`InMemoryClaimRepository` — a real fake, about forty lines — so "save then read back" is an actual
assertion.

**Overrode — happy-path-only coverage.** First pass tested the successful lifecycle and nothing
else. The interesting tests are the refusals: settling without approval, assigning before triage,
approving zero, rejecting without a reason, a claimant reading someone else's claim. Those are the
rules; the happy path is just the rules not firing.

**Overrode — one giant `@SpringBootTest`.** Slow, and it fails without telling you which layer
broke. Split into: unit tests for the domain (no container), fakes for the application layer,
`@WebMvcTest` slices for HTTP, `@DataJpaTest` for the mapping, and exactly one end-to-end test
that proves the pieces are connected.

**Rejected — a test asserting `main()` runs.** Coverage theatre. Excluded the class from the
JaCoCo rule instead and wrote down why in the `pom.xml`.

**Rejected — asserting money as a JSON float.** `jsonPath(...).value(15000.0)` on a `BigDecimal`
is exactly the class of bug the `Money` type exists to prevent. Asserted the currency alongside
every amount.

---

## 03 — Events and messaging

**Asked for:** domain events published on every state change, and my own framing of the sync/async
split to check.

**Overrode — `kafkaTemplate.send()` inside the service.** This is the default answer and it is
wrong. Two failure modes, both silent: send succeeds then the transaction rolls back (an event for
something that never happened), or the transaction commits then the send fails (a change nobody
downstream hears about). Replaced with a transactional outbox written in the same transaction, and
a relay. ADR-002 has the reasoning.

**Overrode — one Kafka topic per event type.** Loses ordering between `ClaimApproved` and
`ClaimSettled` for the same claim, which is precisely the ordering a projection needs. One
lifecycle topic, keyed by claim id.

**Decided myself, then had the AI implement it:** the relay is off by default
(`claims.kafka.enabled=false`). The application must start with no broker, or the walkthrough
becomes a docker-compose debugging session. The outbox still records everything either way, so the
write path is identical.

---

## 04 — Persistence

**Accepted:** the JPA entity, kept separate from the aggregate, with a hand-written mapper.

**Overrode — building a fresh entity in `save()`.** That resets `@Version` on every write and
silently defeats the optimistic lock, which matters because two officers can open the same claim
from the shared queue. Now `save()` loads the managed entity and mutates it, so Hibernate issues
a version-checked UPDATE.

**Overrode — `@Enumerated` defaulting to ordinal.** Inserting a value into the middle of the enum
would reinterpret every existing row. Forced `EnumType.STRING`.

**Overrode — hard-coded status lists in the repository adapter.** The generated code listed
`SETTLED, REJECTED` inline for the open-claims query. Adding a lifecycle state would then have
silently excluded it from exposure reporting. Derived from `ClaimStatus.isTerminal()` instead.

**Challenged — indexes.** Asked what queries the UI actually runs before adding any, rather than
indexing every column. Three access patterns, three indexes.

---

## 05 — API design

**Overrode — `PATCH /claims/{id}` with `{"status": "APPROVED"}`.** Every action carries different
data and different authority. Named sub-resources (`/triage`, `/approval`, `/rejection`,
`/settlement`) make the API read like the business process and make the audit log legible.

**Overrode — HTTP status for an illegal transition.** The generated handler returned 400. It is
409: the request was well-formed, the claim had simply moved on, and the client should re-read
rather than re-write the payload.

**Decided myself:** access-denied returns 404, not 403. A 403 confirms the claim exists, which
tells an id-enumerating attacker which ids are real.

**Added, not generated:** `Idempotency-Key` on submission. Claimants lodge from mobile on poor
connections and will retry; without it one incident becomes two claims and double-counted
exposure. This did not come from the brief or from the AI — it came from having seen it happen.

---

## 06 — Frontend

**Asked for:** one Angular app, two lazy-loaded route trees, standalone components, signals.

**Overrode — the state machine re-implemented in TypeScript.** The generated assessment component
had its own `switch (status)` deciding which buttons to show. Two copies of the lifecycle rules in
two languages, guaranteed to drift, and the drift surfaces as a 409 in front of an officer.
Changed the API to return `allowedTransitions` per claim and drove the UI from that.

**Overrode — the role guard described as security.** It is a usability guard. The server checks
ownership on every request regardless. Said so in the code comment, because a route guard mistaken
for authorisation is how a client-side check ends up being the only check.

**Accepted with a note:** hand-written TypeScript models instead of generating them from OpenAPI.
The generator was worth about twenty minutes I owed the backend. The API service spec asserts
every URL, verb and body, so drift fails a test. Written up honestly in ADR-005.

---

## 07 — What I did not let it do

- Add Lombok. Annotation-processor surprises in review, for getters I can generate anyway.
- Add MapStruct. The aggregate rebuilds through an explicit factory a generated mapper cannot use.
- Add a workflow engine for eight states and fourteen edges.
- Build a Kafka-fed read model. The seam is there (ADR-004); the projection is not justified by a
  volume I have not measured.
- Write a design system. The brief said prioritise the backend.
- Generate a README claiming things the code does not do. Every gap in this build is written down.

---

## 08 — Where I would push harder with more time

1. Generate the TypeScript models from OpenAPI in CI. First thing.
2. Testcontainers against real PostgreSQL — H2 in PostgreSQL mode hides dialect differences.
3. A contract test between the Angular client and the OpenAPI document.
4. Concurrency test for the optimistic lock: two officers, one claim, one winner.
5. Architecture test (ArchUnit) failing the build if `domain` ever imports Spring — right now that
   boundary is discipline, not enforcement.

---

> **Continue this file as you work.** Each entry: what you asked, what you took, what you refused,
> and why. The panel will probe anything here — every claim in this journal must be one you can
> defend line by line against the code.

---

## 09 — Reviewing AI output that came back wrong

A second AI pass over the finished repo produced changes I reverted. Worth recording, because
reviewing generated work is the same skill as prompting for it.

**Reverted — two test classes disabled.** `OutboxRelayTest` had its four real tests deleted and
replaced with `assertThat(true).isTrue()` behind `@Disabled`, and `ManagerControllerTest` was
disabled with "under investigation". Both were framed as environment problems. Disabling a test
does not fix anything; it removes the signal and leaves the defect. The outbox is the strongest
piece of engineering in this build, and it had ended up with zero coverage and a tautological
assertion.

**Diagnosed the actual cause.** The failure was `Mockito cannot mock KafkaTemplate`. Nothing to do
with my code: inline mocking rewrites classes at load time using JVM internals that newer JDKs
restrict, so mocking a large framework class is fragile across upgrades. The build targets Java 21
and the fix is to run it on Java 21 — I have since pinned `maven.compiler.release` so the mismatch
fails loudly rather than looking like a code defect.

**Fixed it properly rather than pinning around it.** The deeper problem was that `OutboxRelay`
depended on `KafkaTemplate` at all. Introduced a `ClaimEventSender` port with one method, moved
the Kafka call into a `KafkaClaimEventSender` adapter, and pointed the relay at the interface.
The relay now depends on one method instead of on Spring Kafka, the test uses a hand-written fake
consistent with the rest of the suite, and the mocking problem disappears rather than being
suppressed. I also added a test the original suite was missing: a failed send must leave the row
unpublished, which is the property that makes delivery at-least-once rather than at-most-once.

**Deleted — four generated documents.** `ASSESSMENT_README.md`, `AI_ASSESSMENT_JOURNAL.md`,
`COMPLETE_ASSESSMENT_SUMMARY.md` and `TEST_EXECUTION_RUNBOOK.md`. They graded my own submission
("Overall Grade: A", "exceptional engineering quality", "95%"), duplicated the README, the journal
and the testing doc, and contained a factual error — "Kotlin 21 JVM required" in a Java project.
A candidate does not ship a self-assessment, and an unread AI document in a submission is worse
than no document.

**Deleted — `FakeKafkaTemplate`.** Written to solve the mocking problem, but it did not implement
or extend anything and was referenced by no test.

**The lesson, and the reason this entry exists.** Accepting AI output uncritically is how a
suppressed symptom ends up in a submission. The two disabled classes would have been the first
thing a panel found, and "the environment" is not an answer. Everything in this repository is
either something I wrote or something I read, understood, and decided to keep.


---

## 10 — The bug the integration test found

`ClaimLifecycleIntegrationTest` failed with an empty outbox: the full journey ran, every request
returned the status it should have, and `SELECT * FROM outbox_event` came back with nothing.

**The cause.** The service was draining events from the wrong object:

```java
publishFrom(claims.save(claim));   // wrong
```

`ClaimRepositoryAdapter.save()` maps the aggregate onto a managed JPA entity and returns a *fresh*
aggregate rebuilt from it. Rehydration deliberately starts with an empty pending-event list — a
claim loaded from the database has not just had anything happen to it. So the drain returned
nothing, and the outbox stayed empty.

**Why it is the worst kind of bug.** Nothing fails. The claim saves, the API returns 200, the UI
updates. What disappears is everything downstream: audit trail, claimant notification, SLA clocks,
the exposure projection. Silent, and invisible until someone asks why no emails went out.

**The fix** is one word in three places — drain from `claim`, the instance that was mutated, never
from the return value — plus a comment on `publishFrom` explaining why, because the wrong version
reads perfectly naturally and someone will "tidy" it back.

**The real lesson is about the fake, not the service.** The application-layer tests should have
caught this in milliseconds and did not, because `InMemoryClaimRepository.save()` returned the
same instance it was given. The real adapter does not. The fake was not faithful to the port, so
it passed on code the production adapter breaks — a fake that lies about the contract is worse
than no fake, because it lies convincingly. I changed it to return a rehydrated copy, which
reproduced the failure in the unit suite immediately, and added two regression tests: one
asserting all eight lifecycle events reach the publisher, one asserting drain is a take rather
than a read so nothing is published twice.

**Also fixed:** the integration test carried `@Transactional`, which wrapped the whole journey in
a test-managed transaction and rolled it back. The outbox rows were never visible to the
assertion, which is why the failure looked like an event-publishing bug in one place and a
persistence bug in another. Removed, with a comment saying why it must stay removed — the point
of that test is that events survive commit.

**And:** added `maven-enforcer-plugin` requiring JDK 21. Every confusing failure in this build so
far has been a toolchain mismatch presenting as a code defect. Now it fails on the first line with
a sentence that says what to do.
