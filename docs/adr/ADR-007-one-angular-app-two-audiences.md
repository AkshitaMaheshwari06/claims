# ADR-007: One Angular application, two lazy-loaded route trees

**Status:** Accepted

## Context

The brief specifies that both audiences access the same Angular application, and asks how a
single codebase serves two distinct user types.

## Decision

One application. Claimant and staff areas are separate lazy-loaded route trees, each behind a
`roleGuard`. Shared concerns — the API client, session, models, the HTTP interceptor — live in
`core/`. No component is shared between the two audiences.

## Why not the alternatives

- **Two builds from one repo** would duplicate the shell, the API client and the deployment, and
  the brief rules it out anyway.
- **One set of components with `@if (isStaff())`** is the tempting one, and it is the trap. The
  two audiences do not do the same things with different labels: a claimant reports and waits, an
  officer triages, assesses and decides. Conditionals inside shared components would grow until
  neither path was readable, and the claimant's bundle would contain the assessment screens.

## What this buys

- **A claimant never downloads staff code.** Lazy loading is a privacy and payload property here,
  not just a performance one.
- **A third audience is a new route tree**, not another condition in every template. A broker
  portal would slot in beside the existing two.
- **Vocabulary can differ where it should.** `MyClaimsComponent` translates `UNDER_ASSESSMENT`
  into "Being assessed". Claimants should not have to read our internal state names, and staff
  should see the exact state because they act on it.

## What is deliberately absent

State management (NgRx or similar). The screens are read-fetch-render with a reload after each
action; there is no cross-component state worth a store. Adding one would be ceremony. The
signals in each component are sufficient, and if a shared cache becomes necessary it belongs in
`ClaimsApiService` first.

Styling is minimal by choice — a design system was not what the brief asked us to prioritise, and
time in CSS was time not spent on the backend.
