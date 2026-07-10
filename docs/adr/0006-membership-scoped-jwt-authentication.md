# ADR-0006: Use self-contained membership-scoped JWT authentication

**Status:** Accepted
**Date:** 2026-07-10

## Context

The hosted demo must be self-contained while preventing callers from choosing a tenant through an untrusted header. Users may have different roles in different tenants.

## Decision

Store users, Argon2id password hashes, tenant memberships, and refresh sessions locally. Login resolves active memberships; tenant selection issues a 15-minute RS256 access JWT scoped to one membership. Refresh tokens have at least 256 random bits, a 7-day idle and 30-day absolute lifetime, rotate in Secure HttpOnly cookies, and are stored only as SHA-256 hashes. Application use cases enforce `AP_ADMIN`, `AP_OPERATOR`, and `AUDITOR` permissions.

## Consequences

- The demo has no external identity-provider dependency.
- Tenant and role derive from trusted membership.
- Password/session security becomes application responsibility.
- Tenant switching requires token exchange.
- A future external IdP can replace credential verification while preserving membership and tenant execution boundaries.
