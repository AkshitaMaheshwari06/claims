# ADR-001: One deployable, with module boundaries inside it

**Status:** Accepted

## Context

The brief asks whether the backend is one service or several. Claims processing has at least
four candidate concerns: intake, assessment, notification, and reporting. The obvious "senior
engineer" answer is microservices, and it is the wrong one here.

## Decision

Build one deployable Spring Boot application, organised into packages by role in the
architecture (`domain`, `application`, `adapter`) with the aggregate boundary — the Claim —
enforced in code rather than by a network hop.

## Why

- **Nothing here has an independent scaling profile yet.** Intake and assessment traffic are
  the same order of magnitude and rise together; there is no component that needs to scale on
  its own. Splitting for scale we cannot demonstrate is speculative.
- **A claim's lifecycle is one consistency boundary.** Triage, assignment and decision all
  mutate the same aggregate. Split across services, every transition becomes a distributed
  transaction or a saga, and we would be writing compensation logic for a problem we created.
- **Six markets, one process.** The variation across Chubb APAC markets is in policy rules and
  currency, not in the shape of the workflow. That is configuration, not separate services.
- **Boundaries are what actually matter, and they are preserved.** The domain has no framework
  imports, the application layer talks to outbound ports, and the events are already published.
  Extracting reporting or notification later is a build-file change and a consumer, not a rewrite.

## What this costs

One team's deploy blocks another's if the codebase grows. A runaway query in reporting can
affect intake, since they share a connection pool. Both are real, and both are cheaper right now
than the operational surface of four services with four pipelines and a distributed trace to read
before anyone can debug anything.

## What would change our mind

Reporting query load starting to interfere with intake latency; a market needing to deploy on
its own cadence for regulatory reasons; or the assessment domain growing rules complex enough
that a separate team owns it. The first of those is the most likely, and ADR-004 describes the
seam it would be extracted along.
