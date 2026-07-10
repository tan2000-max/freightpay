# FreightPay Render Live Deployment Design

**Date:** 2026-07-10  
**Status:** Implemented; live provisioning and acceptance pending
**Scope:** A temporary, genuinely live reviewer environment on Render's free tier

## Context

FreightPay has a static GitHub Pages demonstration and a complete local Docker Compose environment. The Pages build intentionally uses deterministic representative data; it does not call a public backend. The live deployment runs the real React application, Spring Boot GraphQL API, authentication flow, Flyway migrations, and PostgreSQL database from one generated Render HTTPS URL.

The deployment is for skill-test review rather than production traffic. It must preserve the application's existing security and financial invariants while acknowledging Render free-tier cold starts, database expiration, and lack of backups.

## Decisions

- Hosting provider: Render free tier.
- Region: Oregon for both the web service and PostgreSQL.
- Public address: Render-generated HTTPS URL.
- Runtime topology: one combined Spring Boot web service plus one Render PostgreSQL database.
- Browser/API relationship: same origin.
- Authentication: existing self-contained RS256 JWT and rotating refresh sessions.
- Reviewer access: six distinct seeded users across two organizations.
- Registration: disabled.
- Seed lifecycle: explicit, transactional, idempotent, and enabled only by environment configuration.
- Reviewer mutations: persistent until the free database expires; no automatic reset.
- Documentation: README contains the final URL, free-tier limitations, and all reviewer credentials.

## Alternatives Considered

### Separate Render static site and backend

This keeps frontend and backend deployments independent, but generated Render domains would make the cookie-backed authentication flow cross-origin. It would require broader CORS rules and `SameSite=None`, weakening the existing strict same-origin design without adding meaningful value to the exercise.

### Public Nginx service plus private Spring Boot service

This preserves same-origin authentication, but consumes two free web-service instances, adds another cold start, and creates a second runtime boundary to operate. It is unnecessary for a transactional modular monolith.

### Selected: combined Spring Boot service

The combined service uses one free web-service instance, preserves `SameSite=Strict`, deploys compatible frontend and backend versions atomically, and remains aligned with the modular-monolith architecture.

## Runtime Architecture

```mermaid
flowchart TB
    Reviewer["Reviewer browser"] -->|"HTTPS"| Web["Render Spring Boot web service"]
    Web --> Static["React production assets"]
    Web --> Auth["/auth"]
    Web --> GraphQL["/graphql"]
    Web --> Webhooks["/webhooks"]
    Web --> Health["/actuator/health"]
    Web -->|"private database connection"| DB[("Render PostgreSQL")]
```

Only the web service is public. PostgreSQL uses Render's private connection details and is never exposed to the browser.

## Build and Packaging

A repository-root multi-stage Dockerfile will:

1. Install the locked Node 24 dependencies and build React in live mode with a same-origin API base.
2. Copy the generated frontend assets into the backend build context.
3. Run the Maven package phase on Java 21.
4. Produce a minimal Java 21 runtime image containing one Spring Boot JAR.

The runtime starts one Java process and binds to Render's assigned `PORT`. Spring's forwarded-header handling recognizes Render HTTPS. Static assets receive immutable cache headers, while the HTML shell does not.

React client routes fall back to `index.html`. The fallback must never intercept `/auth`, `/graphql`, `/webhooks`, `/actuator`, or static-asset misses.

## Render Blueprint

`render.yaml` will define:

- one Docker web service using the repository-root live Dockerfile;
- one free PostgreSQL database;
- `/actuator/health/readiness` as the web-service health check;
- automatic deploys from `main`;
- database connection variables sourced from the Render database;
- explicit secret placeholders for format-sensitive values that must be generated outside the repository and entered in the Render dashboard.

The service will not become ready until Flyway, JPA validation, JWT configuration, and the optional bootstrap have succeeded.

## Production Configuration and Secrets

The live service requires:

- PostgreSQL URL, username, and password;
- RSA private and public PEM keys for RS256 tokens;
- a 32-byte webhook AES master key;
- the generated Render origin for exact origin and CSRF validation;
- `FREIGHTPAY_BOOTSTRAP_ENABLED=true`; and
- `FREIGHTPAY_BOOTSTRAP_PASSWORD=FreightPay!2026`.

The RSA keys and webhook master key never appear in Git, the image, build logs, or the README. The webhook key is supplied manually because application startup requires Base64 that decodes to exactly 32 bytes, a format that a generic generated value does not guarantee. The reviewer password is intentionally public and documented because this is a shared demonstration environment; it is still supplied at runtime and stored only as an Argon2id hash in PostgreSQL.

Refresh cookies remain `HttpOnly`, `Secure`, `SameSite=Strict`, and scoped to `/auth`. The double-submit CSRF cookie remains readable, secure, strict, and scoped to `/`. Self-registration remains absent.

## Seed Organizations and Users

### Northstar Logistics

| Role | Email | Password |
|---|---|---|
| `AP_ADMIN` | `admin@northstar.test` | `FreightPay!2026` |
| `AP_OPERATOR` | `operator@northstar.test` | `FreightPay!2026` |
| `AUDITOR` | `auditor@northstar.test` | `FreightPay!2026` |

### Maple Freight Systems

| Role | Email | Password |
|---|---|---|
| `AP_ADMIN` | `admin@maplefreight.test` | `FreightPay!2026` |
| `AP_OPERATOR` | `operator@maplefreight.test` | `FreightPay!2026` |
| `AUDITOR` | `auditor@maplefreight.test` | `FreightPay!2026` |

Each user has exactly one active membership. No identity belongs to both organizations, so login never requires an ambiguous tenant choice and tenant isolation is directly testable.

Each organization receives its own USD/CAD rate version, chart of accounts, vendors, draft/sent/overdue/paid invoices, partial payments, and a balanced refund. Business identifiers and provider references are unique within their required scopes.

## Bootstrap Transaction and Idempotency

Bootstrap is disabled unless explicitly enabled. Each organization is seeded in a separate transaction using its stable public key as the existence boundary.

- If the organization exists, its complete seed is skipped.
- If any user, membership, account, vendor, invoice, payment, refund, or journal creation fails, the organization transaction rolls back.
- A retry can safely seed a previously failed organization without duplicating the successful organization.
- Restarts and redeployments never append duplicate financial history.
- All identifiers use the existing injected Snowflake `IdGenerator<Long>`.
- Tenant-owned data is created through the existing domain commands under an explicit tenant context.

The bootstrap contains no native repository queries and does not bypass ledger, payment, refund, FX, role, or tenancy invariants.

## Role Expectations

- `AP_ADMIN` can perform administrative master-data, FX, journal, payment, and refund operations allowed by the existing domain policies.
- `AP_OPERATOR` can perform the operational AP actions allowed by the existing command policies but cannot execute administrator-only controls.
- `AUDITOR` is read-only and all mutations are denied.

The deployment does not introduce new role semantics; it seeds identities that exercise the current authorization model.

## Failure Handling and Recovery

- Missing or malformed required secrets abort startup.
- Database connection failures and failed Flyway migrations abort startup.
- A failed organization seed rolls back atomically.
- Readiness remains false until startup and bootstrap complete.
- An unhealthy deployment is not considered releasable.
- Render retains recent deployment history for rollback, subject to free-tier retention.
- Reviewer-visible GraphQL and REST errors continue using the existing stable error and correlation-ID contracts.

Free Render web services sleep after inactivity and can take roughly one minute to wake. The free PostgreSQL database has 1 GB of storage, expires after 30 days, and provides no backups. The README will disclose these limits next to the live URL.

## Verification Strategy

### Automated

- Testcontainers integration test proving exactly two tenants, six users, six memberships, and all three roles per tenant.
- Login test for every documented credential.
- Tenant isolation tests proving identities cannot read or mutate the other organization's data.
- Authorization tests for admin, operator, and auditor boundaries.
- Bootstrap restart test proving no duplicates.
- Bootstrap failure test proving organization-level rollback.
- Production image build test.
- Container smoke test for React shell, SPA deep links, GraphQL routing, and readiness.
- Secret scan ensuring private keys and encryption keys are absent from tracked files and built assets.
- Existing backend, frontend, migration, financial-invariant, and container suites remain mandatory.

### Live deployment

- Wait through a cold start and confirm readiness.
- Log in as all six identities and verify the displayed organization and role.
- Compare organization dashboards to prove separate financial histories.
- Complete an admin invoice, send, partial payment, refund, and ledger inspection flow.
- Confirm an operator-only boundary and an administrator-only denial.
- Confirm an auditor mutation is denied and no financial history changes.
- Refresh the browser to verify rotating refresh-cookie recovery.
- Load a React deep link directly.
- Verify the final Render URL and documented credentials from a clean browser session.

## Documentation Changes

The README will distinguish:

- the live Render environment;
- the static GitHub Pages representative-data demo;
- the local Docker Compose environment;
- all six reviewer identities;
- Render cold-start behavior;
- the 30-day database expiration and no-backup limitation; and
- commands for the focused DOCX tests and full verification suite.

## Non-Goals

- Self-registration or password reset.
- Custom domains.
- Paid Render resources, high availability, backups, or point-in-time recovery.
- Splitting frontend and backend into independent runtime services.
- Automatic periodic seed resets.
- Production payment-provider credentials or real money movement.

## Acceptance Criteria

The deployment is complete only when:

1. The generated Render HTTPS URL serves the real React application and Spring Boot API.
2. The application uses the live Render PostgreSQL database.
3. Flyway and the production bootstrap succeed from an empty database.
4. All six documented identities can log in with their expected organization and role.
5. Cross-tenant access is denied.
6. Admin, operator, and auditor permissions match the current domain policies.
7. A real invoice/payment/refund flow creates balanced immutable ledger history.
8. Local and CI verification remain green.
9. No private key or encryption secret is committed.
10. The README contains the working URL, credentials, limitations, and test instructions.
