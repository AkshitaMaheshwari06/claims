# Copilot instructions

GitHub Copilot reads this file automatically for every suggestion in this repository. It is the
cheapest available lever on output quality: constraints stated once here beat re-typing them in
every chat prompt, and they cost no tokens per request.

## Architecture — non-negotiable

Hexagonal. The dependency arrow points inward, always.

- `domain/` — **zero framework imports.** No Spring, no JPA, no Jackson. `java.*` only.
- `application/` — use cases and outbound *ports* (interfaces). Declared here, implemented outside.
- `adapter/in/web/` — controllers and DTOs. No business logic, no claim-state conditionals.
- `adapter/out/` — JPA, outbox, Kafka. Implements the ports.

If a suggestion would add `org.springframework` to `domain/`, it is wrong regardless of how
convenient it is.

## Domain rules

- `Claim` is the aggregate root. **Nothing outside it changes its status.** There is no setter.
- Every status change goes through `transitionTo`, which consults `ClaimStatus`'s transition table.
- Money is **always** `Money` (amount + currency), never a bare `BigDecimal`. Six APAC markets.
- Time is **always** an injected `java.time.Clock`. Never `Instant.now()` or `LocalDate.now()`
  without a clock.
- The aggregate **records** events into a private list. It does not publish them.
- Events are published through `DomainEventPublisher`, which writes to the outbox inside the
  caller's transaction. Never call `kafkaTemplate.send()` from a service.

## Java style

- Java 21. Records for value objects and DTOs, sealed interfaces for closed hierarchies.
- Constructor injection. No `@Autowired` on fields.
- No Lombok. No MapStruct. Mappers are hand-written.
- Validate at construction and throw, rather than allowing an invalid object to exist.

## Comments

Comment **why**, never **what**. `// increment the counter` is noise. A comment earns its place if
it explains a decision a reader would otherwise question:

```java
// Not the claimant's estimate: the policy is unverified at submission, and booking their
// number as liability would overstate exposure on the manager dashboard immediately.
Money zeroReserve = Money.zero(incident.estimatedLoss().currency());
```

## Tests

- JUnit 5 + AssertJ. `@Nested` classes grouped by behaviour, `@DisplayName` in business language.
- **Fakes, not mocks, for the outbound ports.** A stubbed `save` returns what it was told to and
  passes whether or not the service saved anything.
- Test the **refusals**, not just the happy path. Those are the rules.
- Fixed `Clock` in every test that touches time.
- Never assert a money amount as a JSON float.

## Angular

- Standalone components, signals, `inject()`. `@if` / `@for` control flow, not `*ngIf` / `*ngFor`.
- All HTTP through `ClaimsApiService`. **No component builds a URL.**
- **Never re-implement the claim state machine in TypeScript.** Render actions from the server's
  `allowedTransitions`.
- No NgRx. No shared components between the claimant and staff route trees.

## Do not suggest

- `@Data` / Lombok, field injection, `Instant.now()` in domain code
- A `setStatus` on `Claim`, or claim-state `if` statements in a service or controller
- `kafkaTemplate.send()` outside the relay
- `EnumType.ORDINAL` (implicit or explicit)
- Tests that only exercise generated accessors
