# ADR-006: Identity by header; real authentication deferred

**Status:** Accepted, with a known and deliberate gap

## Context

Two distinct audiences use this system and one of them must not see the other's data. Building
real authentication — an identity provider, OIDC flow, token validation, role claims, session
handling — is comfortably more than the whole time box.

## Decision

The caller's identity arrives as `X-User-Id` and `X-User-Role` headers, injected by the Angular
client's interceptor. **Authorisation is still enforced server-side**: every claimant read and
write goes through `loadOwnedBy`, which throws `ClaimAccessDeniedException` if the claim belongs
to someone else.

## Why this is not the same as "no security"

The distinction matters, and it is the thing to probe in the walkthrough:

- **The client is not trusted for authorisation.** The Angular `roleGuard` decides which screens
  to render. It does not decide who may read a claim — the server does, on every request,
  regardless of what the client sent.
- **The ownership check is in the application layer, not in a controller.** Every current and
  future entry point to those use cases goes through it.
- **The gap is exactly one thing: the headers are unauthenticated.** Anyone who can reach the API
  directly can claim to be any user. That is a complete compromise, and it is why this is written
  down as a gap rather than described as a design.

## What replacing it looks like

Add `spring-boot-starter-oauth2-resource-server`, validate the gateway's JWT, and read the
subject and role claims where the headers are read now. The application layer does not change,
because it never looked at HTTP — it takes a `claimantId` argument. The Angular side changes one
file: the interceptor sets `Authorization` instead of `X-User-Id`.

## A related decision

An access-denied claim returns **404, not 403**. A 403 confirms that a claim with that id exists,
which is itself a disclosure — an attacker enumerating ids learns which are real. The claimant
sees the same response whether the claim belongs to someone else or does not exist.
