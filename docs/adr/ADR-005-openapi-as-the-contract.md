# ADR-005: The server generates the contract; the client conforms to it

**Status:** Accepted

## Context

The brief asks what the contract between frontend and backend is, and who defines it.

## Decision

The backend defines it. `springdoc-openapi` generates the OpenAPI document from the controllers
and DTOs at `/v3/api-docs`. The Angular client's TypeScript interfaces mirror that document.

## Why the server and not a shared schema repository

The lifecycle rules live in the backend (ADR-003). A contract-first schema in a separate repo
would let the two drift the moment someone changes a DTO without updating the schema, and the
drift would be discovered at runtime. Generating from the code that actually serves the requests
means the document cannot be wrong about what the server does.

The trade-off is that the frontend has no veto. In a team with separate frontend and backend
owners that friction matters, and contract-first would be the better answer. With one engineer
building both tiers in a time box, it is pure overhead.

## The honest gap

The TypeScript interfaces in `claim.models.ts` are **hand-written, not generated**. Setting up
`openapi-typescript` as a build step was worth about twenty minutes that were better spent on the
backend, given the brief's explicit instruction to prioritise it. That means the two can drift.
What contains the risk:

- The surface is one file and roughly eighty lines.
- `claims-api.service.spec.ts` asserts the exact URLs, verbs, bodies and headers the backend
  expects, so a mismatch fails a test rather than a user.
- `allowedTransitions` comes from the server, so the client cannot drift on the part that
  matters most — the lifecycle rules.

Generating these is the first item in "what I would do next".

## One consequence worth calling out

Enums cross the wire as **strings, not ordinals**. Storing or transmitting an enum ordinal means
that inserting a value into the middle of the enum silently reinterprets every existing record.
`ClaimStatus` and `ClaimType` are `@Enumerated(EnumType.STRING)` in the entity for the same reason.
