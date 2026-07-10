# ADR-0001: Use a transactional modular monolith

**Status:** Accepted
**Date:** 2026-07-10

## Context

Invoice state, payment identity, refund allocation, and double-entry journals must agree atomically. Splitting those responsibilities into services would require distributed consistency machinery that does not improve the skill-test outcome.

## Decision

Build one Spring Boot deployable organized into verified feature modules. Modules own their domain and repositories and communicate through explicit application interfaces. PostgreSQL is the single transactional store. React remains a separate build artifact in the same monorepo.

## Consequences

- Financial changes use one ACID transaction.
- Local startup, CI, and free hosting stay simple.
- Module boundary tests prevent a flat monolith.
- Independent service scaling and deployment are deferred.
- Later decomposition remains possible because repository access does not cross module boundaries.
