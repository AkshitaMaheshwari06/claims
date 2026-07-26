# ADR-003: The claim lifecycle lives in the aggregate, as an explicit table

**Status:** Accepted

## Context

Claim state transitions are the core business logic. There were three plausible homes: `if`
statements in the service methods, a workflow engine, or the aggregate itself.

## Decision

`ClaimStatus` holds an explicit transition table. `Claim` is the only thing that can change its
own status, and it does so through one private `transitionTo` method that consults the table.
`ClaimApplicationService` contains no conditional logic about claim state at all.

```
SUBMITTED        -> TRIAGED | REJECTED
TRIAGED          -> ASSIGNED | REJECTED
ASSIGNED         -> UNDER_ASSESSMENT | REJECTED
UNDER_ASSESSMENT -> INFO_REQUESTED | APPROVED | REJECTED
INFO_REQUESTED   -> UNDER_ASSESSMENT | REJECTED
APPROVED         -> SETTLED
REJECTED         -> (terminal)
SETTLED          -> (terminal)
```

## Why

- **Testable in milliseconds.** No Spring, no database. The lifecycle test class runs the entire
  state machine faster than a container starts, which is what makes TDD on these rules practical
  rather than aspirational.
- **One place to read.** A new engineer can learn the claims process from one enum. Scattered
  across service methods, the same rules would have to be reverse-engineered from six call sites.
- **Illegal states are unrepresentable, not merely discouraged.** There is no setter. Settling an
  unapproved claim throws rather than producing a claim that has been paid without a decision.
- **A workflow engine was considered and rejected.** BPMN would add a runtime, a modelling tool
  and a deployment artefact to express eight states and fourteen edges. That trade flips when
  business users need to change the process without a deploy; it has not flipped yet.

## Deliberate asymmetries worth defending

- **`APPROVED` leads only to `SETTLED`.** Reversing an accepted liability is a different business
  process with different authority, not a state transition — modelling it as one would let an
  officer quietly undo a decision.
- **`REJECTED` is reachable from every non-terminal state except `APPROVED`.** Fraud and
  policy-coverage problems surface at any point.
- **`INFO_REQUESTED` is a state, not a flag.** It is the only state where the clock is on the
  claimant rather than on us, and workload reporting depends on being able to tell those apart.

## Consequence

The frontend does not duplicate this. The API returns `allowedTransitions` per claim, and the
Angular assessment screen renders exactly those actions. A copy of the state machine in
TypeScript would drift, and the drift would show up as a 409 in front of an officer.
