# Architecture decision records

One file per decision that would be expensive to reverse. Each states the decision, why, what
it costs, and what would change our mind. Written as we went, not reconstructed afterwards.

| # | Decision | Status |
|---|---|---|
| [001](ADR-001-modular-monolith.md) | One deployable, module boundaries inside it | Accepted |
| [002](ADR-002-rest-and-kafka.md) | REST for the user's request, Kafka for what follows | Accepted |
| [003](ADR-003-state-machine-in-the-aggregate.md) | Lifecycle rules live in the Claim aggregate | Accepted |
| [004](ADR-004-reporting-off-the-write-model.md) | Reporting reads the write model, for now | Accepted, time-boxed |
| [005](ADR-005-openapi-as-the-contract.md) | Server-generated OpenAPI is the contract | Accepted |
| [006](ADR-006-authentication-deferred.md) | Header-based identity, real auth deferred | Accepted, with a known gap |
| [007](ADR-007-one-angular-app-two-audiences.md) | One Angular app, two lazy-loaded route trees | Accepted |
