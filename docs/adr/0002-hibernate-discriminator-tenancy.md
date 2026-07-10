# ADR-0002: Use Hibernate discriminator tenancy modeled after Zeus

**Status:** Accepted
**Date:** 2026-07-10

## Context

FreightPay must demonstrate multi-tenant isolation without the operational cost of schema- or database-per-tenant hosting. The user requested the same approach used in Zeus.

## Decision

Use shared tables with non-null `tenant_id` fields annotated with Hibernate `@TenantId`. Resolve a trusted internal tenant from authenticated membership or verified webhook configuration, install it through `CurrentTenantIdentifierResolver`, and clear context in `finally`. All tenant repositories extend a safe base repository. Application repositories use derived queries or JPQL, not native SQL. Indexes and uniqueness constraints begin with `tenant_id`.

## Consequences

- One schema and migration stream serve all demo tenants.
- Tenant filtering applies transparently to ORM queries.
- Identifier and batch methods require safe repository overrides.
- Thread-local cleanup and async propagation are security-critical.
- PostgreSQL RLS is intentionally absent; two-tenant integration tests are mandatory defense evidence.
