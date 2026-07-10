# ADR-0005: Lock a versioned FX rate when an invoice is sent

**Status:** Accepted
**Date:** 2026-07-10

## Context

Tenant-configurable rate history improves auditability, but using a new payment-time rate against an older AP liability creates an FX difference. Realized gain/loss accounting is outside the selected scope.

## Decision

Store immutable tenant-local daily `1 USD = X CAD` versions, with at most one version per date. Every invoice selects an invoice currency and settlement currency, snapshots the latest version effective on its sent date, and persists the full settlement equivalent. Send is rejected atomically if that equivalent or the required complete tenant-base total is below one minor unit. Manual journals apply the same base-value minimum. All payments use the locked settlement currency and all payments/refunds use the snapshot. Partial allocations are cumulative, with exact final remainders. New versions affect only invoices sent on or after their effective date. Persist native and tenant-base amounts; balance journals in base minor units using a single base pivot and `HALF_EVEN` rounding.

## Consequences

- Invoice lifecycle amounts remain internally consistent.
- Native and base AP balances clear without an FX gain/loss account.
- Historical results never change.
- Mixed payment currencies and cross-currency rounding dust are eliminated per invoice.
- The system is not a live-market FX engine.
- Invoice send requires an effective rate even when the initial posting is in tenant base currency.
