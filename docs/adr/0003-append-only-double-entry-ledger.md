# ADR-0003: Use an append-only double-entry ledger

**Status:** Accepted
**Date:** 2026-07-10

## Context

The assignment requires every transaction to be double-entry and every balance to remain derivable from transaction history. Mutable stored balances can drift from history and obscure corrections.

## Decision

Persist immutable journals and entries. Every journal has at least two entries, exactly one debit/credit side per entry, and equal base-currency debit and credit totals. Accounts do not store balances. Refunds and corrections create compensating journals. Admins may post an idempotent manual journal containing exactly one debit and one credit for the same amount and currency. Its non-future effective date is evaluated in the tenant time zone; a required base conversion snapshots the daily rate effective on that date. A positive native posting is rejected atomically when its required complete base total rounds below one minor unit.

## Consequences

- History is independently auditable.
- Balances are deterministic projections.
- Posting validation becomes a hard application invariant.
- The general ledger requirement is directly demonstrable without manufacturing an invoice or payment.
- Manual retries are safe, but the first client reference permanently owns its normalized payload.
- Read performance depends on appropriate indexes and bounded aggregates.
- Historical corrections add entries instead of rewriting rows.
