# ADR-004: Reporting reads the write model — for now

**Status:** Accepted, explicitly time-boxed

## Context

The brief asks what the system needs to know about outstanding liability exposure. That is an
aggregation across every open claim, and it is the query most likely to become a problem at
scale — the classic case for CQRS with a separate read model fed by events.

## Decision

Compute exposure and workload from the write model, in `ClaimReportingService`, against a single
`findAllOpen()` query. Do not build a projection yet.

## Why not the projection now

Building a Kafka-fed read store inside the time box would have meant a consumer, a second schema,
a replay strategy, and eventual-consistency semantics to explain to a manager who refreshes the
dashboard and sees a stale number. That is real work, and none of it is justified by a claim
volume we have not measured. Choosing it anyway would be architecture as decoration.

## Why this is not a corner cut

The seam is already there and it is the honest part of this decision:

- Every state change **already publishes an event** through the outbox. The projection's input
  exists and is ordered per claim.
- The aggregation is **isolated in one class**. Nothing else in the codebase computes a total.
- The API shape (`ExposureSnapshot`, `TeamWorkload`) is **already the read model's shape**, so
  swapping the source does not change the contract the Angular dashboard is written against.

Migrating is: write a consumer that maintains a projection table, and change
`ClaimReportingService` to read it instead. One class, one new consumer, no API change.

## The cost we are accepting

`findAllOpen()` loads every open claim into memory. At a few thousand open claims that is fine.
At a hundred thousand it is not, and the first symptom will be dashboard latency rather than
anything subtle. The `idx_claim_status` index keeps the query itself cheap; the aggregation in
application memory is the part that will not hold.

## What would change our mind

Open claims passing roughly ten thousand, dashboard p95 above a second, or reporting query load
starting to interfere with intake latency. The last of those is also the trigger in ADR-001 for
extracting reporting into its own service — the two decisions move together.
