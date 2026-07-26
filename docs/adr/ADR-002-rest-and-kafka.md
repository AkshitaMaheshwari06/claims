# ADR-002: REST for what the user is waiting on, Kafka for what follows

**Status:** Accepted

## Context

The brief says both REST and Kafka are in use and asks us to decide what belongs to each and
defend it. "Everything async" and "everything sync" are both defensible-sounding and both wrong.

## Decision

**REST/HTTP** for every operation a user is waiting on:

| Operation | Why synchronous |
|---|---|
| Lodge a claim | The claimant needs a claim reference before they close the tab. |
| Read a claim, queue, or dashboard | It is a read. |
| Triage, assign, assess, decide, settle | The officer must know immediately whether the action was accepted — a 409 on an illegal transition is information they act on. |

**Kafka** for everything that happens as a consequence:

| Event | Consumers |
|---|---|
| `ClaimSubmitted`, `ClaimTriaged`, `ClaimAssigned`, `AssessmentStarted` | Audit trail, workload projection |
| `InformationRequested`, `InformationSupplied` | Claimant notification (email/SMS), SLA clock |
| `ReserveAdjusted`, `ClaimApproved`, `ClaimSettled`, `ClaimRejected` | Exposure projection, finance/payments, regulatory reporting |

## Why this line and not another

The dividing question is: **does the user's next action depend on this?** A claimant cannot
track a claim they have no reference for, so submission is synchronous. Nobody is waiting for
the email to send, and the officer should not get a 500 because the SMS gateway is down — so
notification is a consumer.

Making decisions asynchronous would be actively worse. An officer who clicks Approve and gets
`202 Accepted` has no idea whether the approval was legal. The state machine's rejection of an
illegal transition is a business answer, not a transport concern.

## How events are published

Through a **transactional outbox** (`outbox_event`), written in the same database transaction
as the claim itself, drained by a relay. Calling `kafkaTemplate.send()` from the service has two
failure modes that both corrupt downstream state: the send succeeds and the transaction then
rolls back, or the transaction commits and the send fails. The first publishes a lie, the second
loses a fact. The outbox makes the event and the state change atomic.

Delivery is therefore **at-least-once**, and consumers must be idempotent. Each event carries the
claim id and its occurrence time, which is enough for a projection to discard a replay.

Ordering: one topic (`chubb.claims.lifecycle.v1`), keyed by claim id. All events for a claim land
on one partition and stay in order. Per-event-type topics would lose the ordering between
`ClaimApproved` and `ClaimSettled`, which is exactly the ordering a projection depends on.

## What this costs

An outbox table that grows and needs pruning, a relay to operate, and a second failure mode
(relay lag) to monitor. The alternative — losing a `ClaimSettled` event and reporting money we
have already paid as outstanding — is worse.
