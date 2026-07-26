# Architecture

## The domain, first

Everything else follows from getting this right.

**Claim** is the aggregate root and the only consistency boundary in the system. A claim owns its
own lifecycle: nothing outside the aggregate can change its status, adjust its reserve, or record
a decision. The rules are an explicit transition table on `ClaimStatus`.

```
SUBMITTED ──────► TRIAGED ──────► ASSIGNED ──────► UNDER_ASSESSMENT ──┬──► APPROVED ──► SETTLED
    │                 │                │                   ▲          │
    │                 │                │                   │          │
    │                 │                │            INFO_REQUESTED ◄──┘
    │                 │                │                   │
    └─────────────────┴────────────────┴───────────────────┴──────────────► REJECTED
```

Supporting types:

| Type | Why it exists |
|---|---|
| `Money` | Amount **plus currency**, non-negative, two decimal places. Six APAC markets — a bare `BigDecimal` makes an AUD + SGD addition a silent wrong total. |
| `IncidentDetails` | Immutable account of what happened. If a claimant corrects their story, that is a new fact on the timeline, not an edit that erases the original. |
| `ClaimId` | A typed identity, so a claimant id cannot be passed where a claim id is expected. |
| `ClaimEvent` | Sealed interface. Every consumer switch is exhaustive at compile time, so adding an event type breaks the build where a decision is needed rather than falling through a default branch in production. |

Two modelling choices worth defending:

- **The opening reserve is zero at submission.** The claimant's own estimate is recorded, but not
  booked as liability until triage confirms the policy is in force. Otherwise exposure is
  overstated from the moment someone taps submit.
- **`INFO_REQUESTED` is a state, not a boolean flag.** It is the only state where the clock is on
  the claimant rather than on us, and workload reporting is meaningless without that distinction.

## Layers

Hexagonal, and the dependency direction is the point.

```
                   ┌──────────────────────────────────────────┐
   HTTP  ────────► │  adapter/in/web                          │
                   │  controllers, DTOs, exception mapping    │
                   └────────────────────┬─────────────────────┘
                                        ▼
                   ┌──────────────────────────────────────────┐
                   │  application                             │
                   │  use cases, outbound PORTS, reporting    │
                   └────────────────────┬─────────────────────┘
                                        ▼
                   ┌──────────────────────────────────────────┐
                   │  domain                                  │
                   │  Claim, ClaimStatus, Money, events       │
                   │  ── zero framework imports ──            │
                   └──────────────────────────────────────────┘
                                        ▲
                   ┌────────────────────┴─────────────────────┐
                   │  adapter/out                             │
                   │  JPA persistence, outbox, Kafka relay    │
                   └──────────────────────────────────────────┘
```

`domain` imports nothing but `java.*`. That is not aesthetics: it is what makes the entire
business-rule suite run in milliseconds with no container, which is what makes test-driving the
lifecycle practical rather than aspirational.

`application` declares three outbound ports — `ClaimRepository`, `DomainEventPublisher`,
`IdempotencyStore` — and the adapters implement them. The ports are declared by the layer that
*needs* them, not by the layer that satisfies them, which is what keeps the arrow pointing inward.

## A write, end to end

`POST /api/staff/claims/{id}/approval`:

1. **Controller** validates the body, maps to a command. Knows nothing about claim state.
2. **Application service** opens a transaction, loads the aggregate through the port.
3. **Aggregate** checks the transition table. Illegal → `InvalidClaimTransitionException`, nothing
   is written. Legal → status changes, reserve is raised if the settlement exceeds it, and a
   `ClaimApproved` event is recorded internally.
4. **Application service** saves the claim and drains the recorded events to the publisher.
5. **Outbox publisher** writes the event rows — *in the same transaction*.
6. **Commit.** The claim change and its events are now atomic.
7. **Relay** (separate, scheduled) reads unpublished rows, sends to Kafka, marks them published.

Step 5 is the whole reason for the outbox. `kafkaTemplate.send()` at step 4 has two silent failure
modes: the send succeeds and the transaction rolls back, or the transaction commits and the send
fails. One publishes a lie; the other loses a fact.

## Synchronous or event-driven

The dividing question is: **does the user's next action depend on this?**

- **REST** — lodging a claim (the claimant needs a reference before they close the tab), all
  reads, and every lifecycle action (an officer must know immediately whether an approval was
  accepted; a 409 is information they act on).
- **Kafka** — audit trail, claimant notification, SLA clocks, exposure and workload projections,
  finance handoff, regulatory reporting.

One topic, `chubb.claims.lifecycle.v1`, keyed by claim id, so all of a claim's events stay ordered
on one partition. Per-event-type topics would lose the ordering between `ClaimApproved` and
`ClaimSettled`, which is exactly what a projection depends on. Full reasoning in
[ADR-002](adr/ADR-002-rest-and-kafka.md).

## Reads

| Screen | Query | Index |
|---|---|---|
| Claimant's claims | `claimant_id`, newest first | `idx_claim_claimant` |
| Officer's workload | `assigned_officer_id` + open statuses | `idx_claim_officer` |
| Shared intake queue | unassigned + non-terminal, oldest first | `idx_claim_status` |
| Exposure / workload | all non-terminal | `idx_claim_status` |

Three access patterns, three indexes, added because a screen needs them rather than by indexing
every column.

Exposure is aggregated in application memory from the write model. That is a deliberate,
time-boxed choice with a built seam and a named trigger for revisiting it —
[ADR-004](adr/ADR-004-reporting-off-the-write-model.md).

## Reliability

| Concern | Mechanism |
|---|---|
| Duplicate submission | `Idempotency-Key` header, unique-key table. A retry returns the original claim id and creates nothing. |
| Concurrent officers on one claim | `@Version` optimistic lock. The adapter mutates the *managed* entity so the version check actually fires. |
| Event loss or phantom events | Transactional outbox. |
| Duplicate event delivery | At-least-once by design; events carry claim id and occurrence time so consumers can discard replays. |
| Illegal state changes | The transition table, in the aggregate, with no setter to bypass it. |
| Cross-claimant data access | Ownership check in the application layer on every claimant read and write; 404 rather than 403 so the API does not confirm which ids exist. |

## Frontend

One Angular application, two lazy-loaded route trees behind a role guard, sharing only `core/`
(API client, session, interceptor, models). A claimant never downloads the assessment screens.

The assessment screen renders its available actions from `allowedTransitions` on the claim detail
response. There is no copy of the state machine in TypeScript — a second copy would drift, and the
drift would surface as a 409 in front of an officer. [ADR-007](adr/ADR-007-one-angular-app-two-audiences.md).

## What would change next

In order:

1. Generate the TypeScript models from OpenAPI in CI (closes the drift risk in ADR-005).
2. Testcontainers against real PostgreSQL — H2 in PostgreSQL mode hides dialect differences.
3. ArchUnit test failing the build if `domain` ever imports Spring; that boundary is currently
   discipline rather than enforcement.
4. The exposure projection, once open claims or dashboard latency crosses the ADR-004 trigger.
5. Real authentication (ADR-006) — the application layer does not change, only the edge.
6. Document upload against a claim, and the notification consumer for the events already published.
