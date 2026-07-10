# ADR-0004: Use pessimistic invoice locking and database idempotency

**Status:** Accepted
**Date:** 2026-07-10

## Context

Two individually valid payments can collectively overpay an invoice. Webhook retries can also duplicate a committed payment when a response is lost.

## Decision

Authenticate and fingerprint webhook events, enforce unique tenant/provider event and payment identities, lock the invoice with `PESSIMISTIC_WRITE`, recalculate outstanding inside the lock, and commit identity, application, journal, state, and outcome together. A later payment that exceeds refreshed outstanding is rejected in full. Terminal business rejection is persisted; retryable infrastructure failure rolls back.

## Consequences

- One database is the concurrency arbiter.
- Identical retries return the original outcome.
- Payload mismatch is explicit.
- Lock duration must remain short and lock order fixed.
- Deterministic PostgreSQL concurrency tests are required.
