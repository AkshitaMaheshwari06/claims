# Walkthrough notes

For the 30–60 minute session. Structure from the brief: 15–20 min presentation, 10–15 min Q&A,
10 min "what would you do with more time", 5 min your questions.

> **Use this as preparation, not a script.** Every claim below has to be one you can defend
> against the code in front of you.

---

## Presentation (15–20 min)

### 1. What I decided before I generated anything (2 min)

Open with this, because it is the thing being assessed. The brief says AI drives code generation
and what is evaluated is how you direct it.

> "I spent the first block not writing code. An AI given 'build a claims platform' produces a CRUD
> app with a status string, and I'd have spent the rest of the time arguing with it. So I decided
> three things first: the Claim is the aggregate and its lifecycle is the core logic; the backend
> gets the time, per the brief; and reporting gets the *seam* for a projection, not the projection.
> Everything after that was generated against those decisions."

### 2. The domain (4 min) — the heart of it

Show `ClaimStatus` and `Claim`. The three points:

- The transition table is in one enum. Every rule is readable in one place.
- No setter for status. Illegal states are unrepresentable, not discouraged.
- Zero framework imports, so the whole rule suite runs in milliseconds — which is what made
  test-driving it practical.

Then the two modelling choices, because they show domain thinking rather than pattern application:

- **Zero opening reserve.** "The claimant's estimate isn't liability until we've confirmed the
  policy is in force. Booking it at submission overstates exposure on the manager's dashboard from
  the moment someone taps submit."
- **`INFO_REQUESTED` is a state, not a flag.** "It's the only state where the clock is on the
  claimant rather than on us. Workload reporting is meaningless if you can't tell those apart."

### 3. Sync vs async (3 min)

State the rule, not the list: **does the user's next action depend on it?**

Then the outbox, which is the strongest technical point in the build:

> "The default answer is `kafkaTemplate.send()` in the service. That has two silent failure modes:
> the send succeeds and the transaction rolls back — an event for something that never happened —
> or the transaction commits and the send fails — a change nobody downstream hears about. So
> events go to an outbox table in the same transaction, and a relay ships them. That makes
> delivery at-least-once, so consumers have to be idempotent, and the events carry claim id and
> occurrence time so a projection can discard a replay."

### 4. Demo (4 min)

Have it already running. One journey, narrated:

1. Anita reports an incident → note the `Idempotency-Key`.
2. Switch to Dan → the claim is in the queue → triage, assign, start assessing.
3. Dashboard → exposure is **the reserve, not the estimate**. Point at it.
4. Dan asks for information → switch to Anita → she sees the question in plain language, not
   `INFO_REQUESTED`.
5. She answers → Dan approves → settles.
6. Dashboard → exposure released.
7. **H2 console: `SELECT event_type FROM outbox_event ORDER BY id`.** Eight events, in order. This
   is the moment that lands.

### 5. Tests (3 min)

Show `ClaimTest`, specifically the refusal tests.

> "The interesting tests aren't the happy path — that's just the rules not firing. They're
> settling without approval, approving zero, rejecting without a reason, a claimant reading
> someone else's claim. Four layers: domain units, application with hand-written fakes, slices for
> HTTP and JPA, and exactly one end-to-end test that proves the pieces are connected."

If they ask about coverage: 90% line / 80% branch, gate on `verify` not `test`, with named
exclusions. Then say the honest thing: *"100% is achievable by testing accessors and it would make
the suite worse — it inflates the number and dilutes the signal. What I care about is that every
refusal path has a test."*

### 6. What I overrode (3 min) — do not skip this

Pick three from the journal and be specific:

- **Mocks in the service tests.** `when(repo.save(any())).thenReturn(claim)` passes whether or not
  the service saves anything. Replaced with a real fake.
- **`kafkaTemplate.send()` in the service.** Replaced with the outbox.
- **The state machine re-implemented in TypeScript.** The generated assessment screen had its own
  `switch (status)`. Two copies in two languages, guaranteed to drift, and the drift shows up as a
  409 in front of an officer. Changed the API to return `allowedTransitions`.

---

## Q&A — the questions to expect

**"Why not microservices?"**
> Nothing here has an independent scaling profile — intake and assessment rise together. And the
> claim lifecycle is one consistency boundary: triage, assignment and decision all mutate the same
> aggregate, so splitting them turns every transition into a saga I'd be writing compensation
> logic for. What I did do is keep the boundaries real — domain has no framework imports, the
> application talks to ports, the events are already published. Extracting reporting is a consumer
> and a build file, not a rewrite. The trigger would be reporting query load interfering with
> intake latency.

**"You said CQRS matters but you didn't build a read model."**
> Right, and that's the decision I'd most expect to be challenged on. Building the projection
> inside the time box meant a consumer, a second schema, a replay strategy, and eventual
> consistency to explain to a manager who refreshes and sees a stale number — none of it justified
> by a volume I haven't measured. What I did build is the seam: every state change already
> publishes an ordered event, the aggregation is isolated in one class, and the API response shape
> is already the read model's shape. Migrating is one class plus a consumer, no API change. The
> trigger is roughly ten thousand open claims or dashboard p95 above a second.

**"Where's the authentication?"**
> Deliberately deferred, and written down as a gap rather than dressed up. Identity comes in as a
> header standing in for the gateway's JWT. But authorisation *is* enforced server-side — every
> claimant read and write goes through an ownership check in the application layer, and the
> Angular route guard is explicitly commented as usability, not security. Access-denied returns 404
> rather than 403, so the API doesn't confirm which claim ids exist. The gap is exactly one thing:
> the header is unauthenticated. Replacing it is a resource-server dependency and a filter — the
> application layer doesn't change, because it never looked at HTTP.

**"H2 in tests — isn't that a problem?"**
> Yes, and it's in the known-gaps list. H2 in PostgreSQL mode is close, not identical, and dialect
> differences are precisely what it hides. Testcontainers against real PostgreSQL is second on my
> list. I traded it for the application starting with zero infrastructure, which I thought mattered
> more for this exercise.

**"Why is an illegal transition a 409 and not a 400?"**
> The request was well-formed. The claim had simply moved on — someone else may have settled it
> thirty seconds earlier. The client should re-read the claim, not re-write the payload, and 409
> says that. A 400 would send them looking for a bug in their own request body.

**"Why an idempotency key? Nobody asked for that."**
> Claimants lodge from mobile on poor connections and they retry. Without it, one incident becomes
> two claims — which then has to be merged by hand and shows up as double-counted exposure on the
> manager's dashboard. It didn't come from the brief; it came from having seen it happen.

**"Talk me through the optimistic lock."**
> Two officers can open the same claim off the shared queue. `@Version` on the entity, and — this
> is the part that's easy to get wrong — the repository adapter loads the *managed* entity and
> mutates it rather than building a fresh one, because constructing a detached entity resets the
> version and silently defeats the whole thing. It's untested for concurrency, which is on the gap
> list.

**"What's your weakest area here?"**
> Answer honestly. Suggested: *"Frontend depth. The brief said prioritise the backend and I did, so
> the Angular side is functional and thin — no state management, minimal styling, hand-written
> models instead of generated ones. I'd defend each of those individually, but taken together it's
> the least polished part of the submission and I'd rather say so than have you find it."*

---

## "What would you do with more time?" (10 min)

In order, with reasons — the ordering is what is being assessed:

1. **Generate the TypeScript models from OpenAPI in CI.** Cheapest fix, closes a real drift risk.
2. **Testcontainers against PostgreSQL.** Removes the biggest gap between test and production.
3. **ArchUnit test** failing the build if `domain` imports Spring. That boundary is currently
   discipline, and discipline degrades with team size.
4. **Concurrency test for the optimistic lock.** Two officers, one claim, one winner.
5. **The exposure projection**, once the ADR-004 trigger is hit — not before.
6. **Real authentication**, then document upload and the notification consumer for events that are
   already being published.

If pushed on what a *team* would need before this goes near production: CI pipeline, structured
logging with a correlation id threaded through the outbox, dashboards on relay lag and claim age,
and a dead-letter path for events that fail to relay.

---

## Your questions (5 min)

Prepared, not improvised:

- How is the claims domain split across teams today — by market, by line of business, or by tier?
- Where does event-driven work sit in the existing platform? Is there an established outbox or
  schema-registry pattern I'd be adopting?
- What does the AI-assisted workflow look like day to day here — is the journal-and-override
  discipline in this assessment how the team actually works, or is this a hiring exercise?
- What's the hardest thing about claims data across six markets — regulatory reporting, currency,
  or policy rule variation?
