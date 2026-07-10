# FreightPay Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build and publish a production-quality, multi-tenant accounts-payable ledger with invoices, idempotent concurrent payments, balanced refunds, fixed-rate USD/CAD settlement, self-contained JWT authentication, and a desktop-first React console.

**Architecture:** A Java 21 Spring Boot 4.1 transactional modular monolith owns one PostgreSQL database and exposes schema-first GraphQL, REST authentication, and a signed payment webhook. A React 19.2 application uses Apollo Client 4, while module boundaries, Hibernate discriminator tenancy, append-only journals, pessimistic locks, and database uniqueness preserve the approved invariants.

**Tech Stack:** Java 21, Maven 3.9.11, Spring Boot 4.1.0, Spring GraphQL 2.0.x, Spring Security 7.1.x, Hibernate ORM 7.4.x, Lombok 1.18.46, PostgreSQL 17, Flyway, Testcontainers, jqwik, ArchUnit, React 19.2.7, TypeScript, Vite 8.1, Apollo Client 4.x, React Router, Vitest, Testing Library, axe-core, Playwright, Docker Compose, Render Blueprint, GitHub Actions.

## Global Constraints

- Repository-local Git identity is `tan2000-max <taneshat2000@gmail.com>`; do not change global Git configuration.
- Backend is one Maven application under `backend/`; do not create Maven submodules.
- Mirror Zeus package structure inside each bounded context: `domain/entity`, `domain/repository`, `domain/command`, `domain/query`, `domain/service`, and `infra/<adapter>`; never flatten entities, repositories, commands, and transport adapters into one package.
- Use Lombok in the Zeus style: JPA entities use `@Data`, command input classes use `@Data @Builder`, and Spring components use `@RequiredArgsConstructor` with `final` dependencies for constructor injection without boilerplate.
- Shared cross-cutting code belongs under `common/` (`common/multitenant`, `common/repository`, `common/command`, `common/config`, `common/money`, `common/error`, and `common/pagination`).
- Every internal identifier, foreign key, correlation ID, session/family ID, and JWT ID is a Snowflake-generated `Long`; no alternate identifier type is used internally.
- Every tenant-owned JPA entity has a non-null `Long tenantId` annotated with Hibernate `@TenantId`.
- Every tenant-owned repository extends `FreightPayRepository`; application repositories use derived queries or JPQL and no native SQL.
- Tenant context derives from authenticated membership or verified webhook configuration, never from a business input tenant ID, and is cleared in `finally`.
- Money is signed 64-bit integer minor units; rates are `BigDecimal`; binary floating-point is prohibited for authoritative arithmetic.
- Journals and entries are append-only; balances are derived and no account balance column exists.
- Every journal has at least two entries and exact tenant-base debit/credit equality.
- Invoice and settlement currencies, full settlement total, full base total, vendor snapshot, lines, and daily FX snapshot lock when sent.
- Payments and refunds use the invoice send-time daily rate; mixed settlement currencies are rejected.
- Pessimistic invoice/payment locks and database uniqueness are mandatory for payment/refund races and idempotency.
- Access JWTs are RS256 and valid for 15 minutes; refresh tokens rotate with 7-day idle and 30-day absolute limits.
- Passwords use Argon2id with at least 19 MiB, 2 iterations, and parallelism 1.
- UI is desktop-first, original FreightPay branding, WCAG 2.2 AA, and never optimistically confirms financial mutations.
- Backward compatibility is not required.

## File and Module Map

```text
backend/src/main/java/com/freightpay/
├── FreightPayApplication.java
├── common/
│   ├── command/          tenant-aware command execution boundary
│   ├── config/           clocks and GraphQL scalar wiring
│   ├── idgen/            Zeus-style IdGenerator<Long> and Snowflake implementation
│   ├── multitenant/      thread-local context and Hibernate resolver
│   ├── repository/       Zeus-style tenant-safe base repository
│   ├── money/            exact money and FX allocation primitives
│   ├── error/            domain and GraphQL error contracts
│   └── pagination/       cursor connection primitives
├── identity/             domain/{entity,repository,command,service}, infra/{http,security}
├── audit/                domain/{entity,repository,command,query}, infra/graphql
├── fx/                   domain/{entity,repository,command,query,service}, infra/graphql
├── account/              domain/{entity,repository,command,query}, infra/graphql
├── vendor/               domain/{entity,repository,command,query}, infra/graphql
├── ledger/               domain/{entity,repository,command,query,service}, infra/graphql
├── invoice/              domain/{entity,repository,command,query,service}, infra/graphql
├── payment/              domain/{entity,repository,command,query,service}, infra/graphql
├── refund/               domain/{entity,repository,command,query,service}, infra/graphql
├── webhook/              domain/{entity,repository,command}, infra/http
└── dashboard/            domain/query, infra/graphql

frontend/src/
├── app/          router, providers, session, Apollo transport
├── components/   shell and accessible design-system primitives
├── features/     auth, dashboard, invoices, payments, vendors, ledger,
│                 accounts, fx, users, audit
├── graphql/      operations and generated types
└── styles/       tokens, reset, layout, responsive rules
```

---

### Task 1: Repository, backend, and frontend build foundations

**Files:**
- Create: `.editorconfig`, `.gitignore`, `.gitattributes`, `.nvmrc`, `Makefile`
- Create: `backend/pom.xml`, `backend/mvnw`, `backend/mvnw.cmd`, `backend/.mvn/wrapper/maven-wrapper.properties`
- Create: `backend/src/main/java/com/freightpay/FreightPayApplication.java`
- Create: `backend/src/main/resources/application.yml`, `backend/src/test/resources/application-test.yml`
- Create: `backend/src/test/java/com/freightpay/FreightPayApplicationTest.java`
- Create: `frontend/package.json`, `frontend/package-lock.json`, `frontend/tsconfig*.json`, `frontend/vite.config.ts`, `frontend/vitest.config.ts`, `frontend/eslint.config.js`, `frontend/codegen.ts`, `frontend/index.html`
- Create: `frontend/src/main.tsx`, `frontend/src/App.tsx`, `frontend/src/App.test.tsx`
- Create: `frontend/src/test/setup.ts`

**Interfaces:**
- Produces: repeatable `./mvnw verify` and `npm run check` entrypoints used by all later tasks.

- [ ] **Step 1: Write backend and frontend smoke tests**

```java
package com.freightpay;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class FreightPayApplicationTest {
    @Test
    void applicationClassExists() {
        assertThat(FreightPayApplication.class.getPackageName()).isEqualTo("com.freightpay");
    }
}
```

```tsx
import { render, screen } from "@testing-library/react";
import { App } from "./App";

it("renders the FreightPay product name", () => {
  render(<App />);
  expect(screen.getByRole("heading", { name: "FreightPay" })).toBeVisible();
});
```

- [ ] **Step 2: Run smoke tests and verify they fail before scaffolding**

Run: `cd backend && mvn -q test`
Expected: FAIL because `pom.xml` and `FreightPayApplication` do not exist.

Run: `cd frontend && npm test -- --run`
Expected: FAIL because `package.json` and `App` do not exist.

- [ ] **Step 3: Add pinned backend and frontend build configuration**

Use Spring Boot parent `4.1.0`, Java release `21`, and starters for MVC, GraphQL, Data JPA, Security, OAuth2 resource server, Validation, Actuator, PostgreSQL, Flyway PostgreSQL, and Cache. Add Bouncy Castle, Testcontainers PostgreSQL/JUnit, jqwik, ArchUnit, Spring GraphQL test, JaCoCo, PIT mutation testing, Spotless, and Maven Enforcer. Configure compiler `-parameters`, UTC JVM tests, and reproducible builds.

Use React `19.2.7`, React DOM `19.2.7`, Vite `8.1.x`, Apollo Client `4.x`, GraphQL, RxJS, React Router, GraphQL Code Generator client preset, Testing Library, Vitest, axe-core, Playwright, ESLint, and Prettier. `npm run graphql:codegen` reads the backend SDL files plus frontend operations. `npm run check` executes codegen verification, typecheck, lint, unit tests, and production build.

```java
package com.freightpay;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
@SpringBootApplication
public class FreightPayApplication {
    public static void main(String[] args) {
        SpringApplication.run(FreightPayApplication.class, args);
    }
}
```

```tsx
export function App() {
  return <h1>FreightPay</h1>;
}
```

- [ ] **Step 4: Verify both build foundations**

Run: `cd backend && ./mvnw test`
Expected: PASS with one test.

Run: `cd frontend && npm run check`
Expected: PASS with one component test and a successful Vite build.

- [ ] **Step 5: Commit**

```bash
git add .editorconfig .gitignore .gitattributes .nvmrc Makefile backend frontend
git commit -m "build: scaffold FreightPay applications"
```

### Task 2: PostgreSQL schema, tenant context, and isolation proof

**Files:**
- Create: `backend/src/main/resources/db/migration/V1__identity_tenancy_audit.sql`
- Create: `backend/src/main/java/com/freightpay/common/multitenant/TenantContext.java`, `TenantContextThreadLocal.java`, `TenantIdentifierResolver.java`
- Create: `backend/src/main/java/com/freightpay/common/command/Command.java`, `CommandExecutor.java`, `TenantAwareExecutionCommand.java`, `RootTenantExecutionCommand.java`, `impl/CommandExecutorImpl.java`
- Create: `backend/src/main/java/com/freightpay/common/repository/FreightPayRepository.java`
- Create: `backend/src/main/java/com/freightpay/identity/domain/entity/Tenant.java`
- Create: `backend/src/main/java/com/freightpay/identity/domain/repository/TenantRepository.java`
- Create: `backend/src/main/java/com/freightpay/audit/domain/entity/AuditEvent.java`
- Create: `backend/src/main/java/com/freightpay/audit/domain/repository/AuditEventRepository.java`
- Create: `backend/src/main/java/com/freightpay/audit/domain/command/RecordAuditEventCommand.java`
- Create: `backend/src/test/java/com/freightpay/support/PostgresIntegrationTest.java`
- Create: `backend/src/test/java/com/freightpay/common/multitenant/TenantIsolationIntegrationTest.java`

**Interfaces:**
- Produces: `CommandExecutor.executeWithinTenant(TenantContext, Command<T>)`, `TenantContextThreadLocal.requireTenantContext()`, and tenant-filtered `FreightPayRepository<T, Long>`.
- Produces: shared Testcontainers PostgreSQL 17 base test.

- [ ] **Step 1: Write the two-tenant isolation and cleanup tests**

```java
@Test
void findByIdCannotCrossTenantBoundary() {
    Long eventId = commandExecutor.executeWithinTenant(systemTenant(TENANT_A),
            () -> recordAuditEventCommand.execute(data("TENANT_PROBE", TENANT_A)).getId());
    commandExecutor.executeWithinTenant(systemTenant(TENANT_B),
            () -> assertThat(auditEventRepository.findById(eventId)).isEmpty());
}

@Test
void tenantContextIsClearedWhenCommandThrows() {
    assertThatThrownBy(() -> commandExecutor.executeWithinTenant(systemTenant(TENANT_A), () -> {
        throw new IllegalStateException("boom");
    })).isInstanceOf(IllegalStateException.class);
    assertThat(TenantContextThreadLocal.getTenantContext()).isNull();
    assertThat(tenantIdentifierResolver.resolveCurrentTenantIdentifier())
            .isEqualTo(TenantIdentifierResolver.UNSCOPED_TENANT_ID);
}
```

- [ ] **Step 2: Run focused tests and verify tenant infrastructure is absent**

Run: `cd backend && ./mvnw -Dtest=TenantIsolationIntegrationTest test`
Expected: FAIL on missing tenant classes and migration.

- [ ] **Step 3: Implement Zeus-style discriminator tenancy**

```java
@Builder
@Data
public class TenantContext {
    private Long tenantId;
    private Long userId;
    private Long membershipId;
    private Long sessionId;
    @Builder.Default private Set<String> roles = Set.of();
}
```

```java
@Entity
@Data
public class AuditEvent {
    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private Long tenantId;
}
```

`FreightPayRepository` is a Zeus-style `@NoRepositoryBean` interface with default query-backed identifier lookup and deletion methods; there is no custom `SimpleJpaRepository` implementation. The migration creates separate `identity_schema` and `audit_schema` module schemas, plus `tenant`, `app_user`, `tenant_membership`, `refresh_session`, and `audit_event`, with tenant-leading indexes and database checks.

`RecordAuditEventCommand.execute(RecordAuditEventCommandData)` is available from this task onward so every security and financial command records its event in the same transaction.

- [ ] **Step 4: Prove positive visibility, negative isolation, and finally cleanup**

Run: `cd backend && ./mvnw -Dtest=TenantIsolationIntegrationTest test`
Expected: PASS for Tenant A visibility, Tenant B non-visibility, identifier lookup/deletion isolation, nested-execution safety, and exception cleanup.

- [ ] **Step 5: Commit**

```bash
git add backend/src/main backend/src/test
git commit -m "feat: establish tenant isolation boundary"
```

### Task 3: Self-contained authentication, membership-scoped JWTs, and roles

**Files:**
- Create: `backend/src/main/java/com/freightpay/identity/domain/entity/AppUser.java`, `TenantMembership.java`, `RefreshSession.java`, `Role.java`
- Create: `backend/src/main/java/com/freightpay/identity/domain/repository/AppUserRepository.java`, `TenantMembershipRepository.java`, `RefreshSessionRepository.java`
- Create: `backend/src/main/java/com/freightpay/identity/domain/command/LoginCommand.java`, `SelectTenantCommand.java`, `RefreshSessionCommand.java`, `LogoutCommand.java`
- Create: `backend/src/main/java/com/freightpay/identity/domain/service/AuthService.java`, `RefreshTokenService.java`
- Create: `backend/src/main/java/com/freightpay/identity/infra/security/PasswordConfiguration.java`, `JwtConfiguration.java`, `JwtService.java`, `JwtTenantFilter.java`, `SecurityConfiguration.java`
- Create: `backend/src/main/java/com/freightpay/identity/infra/http/AuthController.java`
- Create: `backend/src/test/java/com/freightpay/identity/domain/service/AuthServiceIntegrationTest.java`
- Create: `backend/src/test/java/com/freightpay/identity/infra/http/AuthControllerTest.java`

**Interfaces:**
- Produces: `AuthService.login(LoginCommandData)`, `selectTenant(SelectTenantCommandData)`, `refresh(RawRefreshToken)`, and `logout(RawRefreshToken)`.
- Produces: JWT-derived `TenantContext(userId, membershipId, tenantId, roles, sessionId)` installed for product requests.

- [ ] **Step 1: Write authentication lifecycle tests**

```java
@Test
void refreshRotationRevokesFamilyOnReuse() {
    SessionTokens first = authService.selectTenant(login(), TENANT_A);
    SessionTokens second = authService.refresh(first.refreshToken());
    assertThatThrownBy(() -> authService.refresh(first.refreshToken()))
            .isInstanceOf(RefreshTokenReuseException.class);
    assertThatThrownBy(() -> authService.refresh(second.refreshToken()))
            .isInstanceOf(RevokedSessionException.class);
}

@Test
void jwtCannotSelectAnUnownedTenant() {
    assertThatThrownBy(() -> authService.selectTenant(login(), TENANT_B))
            .isInstanceOf(ForbiddenException.class);
}
```

- [ ] **Step 2: Run authentication tests and verify failure**

Run: `cd backend && ./mvnw -Dtest='AuthServiceIntegrationTest,AuthControllerTest' test`
Expected: FAIL because auth services and security configuration do not exist.

- [ ] **Step 3: Implement password, access-token, and refresh-token contracts**

```java
@Bean
PasswordEncoder passwordEncoder() {
    return new Argon2PasswordEncoder(16, 32, 1, 19_456, 2);
}
```

JWT claims are `sub`, `membership_id`, `tenant_id`, `role`, `sid`, `jti`, `iss`, `aud`, `iat`, `nbf`, and `exp`. Generate RSA keys from configured PEM in production and a deterministic test key only under the test profile. Refresh tokens contain 32 random bytes, store SHA-256 digests, rotate transactionally, and set `Secure; HttpOnly; SameSite=Strict; Path=/auth` cookies. Protect state-changing cookie endpoints with exact origin plus CSRF double-submit header.

Apply bounded in-memory token-bucket limits per normalized email/IP to login and per session/IP to refresh; use stricter provider-key/IP limits for webhooks in Task 8. Security configuration pins CORS origins, disables GraphiQL/introspection outside development, emits secure headers, and never logs credentials or tokens.

- [ ] **Step 4: Verify role and tenant enforcement**

Run: `cd backend && ./mvnw -Dtest='AuthServiceIntegrationTest,AuthControllerTest' test`
Expected: PASS for generic login failures, tenant selection, RS256 validation, 15-minute expiry, rotation, reuse-family revocation, logout, and disabled membership rejection.

- [ ] **Step 5: Commit**

```bash
git add backend/src/main backend/src/test
git commit -m "feat: add membership scoped authentication"
```

### Task 4: Money, daily FX, and cumulative allocation primitives

**Files:**
- Create: `backend/src/main/resources/db/migration/V2__fx_accounts_vendors.sql`
- Create: `backend/src/main/java/com/freightpay/common/money/Currency.java`, `MoneyMath.java`
- Create: `backend/src/main/java/com/freightpay/fx/domain/entity/ExchangeRate.java`
- Create: `backend/src/main/java/com/freightpay/fx/domain/repository/ExchangeRateRepository.java`
- Create: `backend/src/main/java/com/freightpay/fx/domain/service/ExchangeRateSnapshot.java`, `FxService.java`, `CumulativeAllocation.java`
- Create: `backend/src/test/java/com/freightpay/fx/domain/service/FxServiceTest.java`
- Create: `backend/src/test/java/com/freightpay/fx/domain/service/CumulativeAllocationProperties.java`
- Create: `backend/src/test/java/com/freightpay/fx/domain/repository/ExchangeRateRepositoryIntegrationTest.java`

**Interfaces:**
- Produces: exact minor-unit arithmetic using `long` plus an explicit `Currency`; no unused money wrapper.
- Produces: `FxService.snapshotFor(LocalDate)`, `convert(long, Currency, Currency, ExchangeRateSnapshot)`.
- Produces: `CumulativeAllocation.allocate(long sourceTotal, long invoiceTotal, long baseTotal, long proposedCumulative, long currentInvoiceCoverage, long currentBaseCoverage)`.

- [ ] **Step 1: Write formula and property tests**

```java
@Property
void arbitraryPartitionsConsumeExactFinalRemainder(
        @ForAll @LongRange(min = 1, max = 10_000_000) long source,
        @ForAll @LongRange(min = 1, max = 10_000_000) long invoice,
        @ForAll @LongRange(min = 1, max = 10_000_000) long base) {
    AllocationState state = AllocationState.empty();
    for (long part : Partitions.deterministic(source)) {
        state = state.apply(CumulativeAllocation.allocate(
                source, invoice, base, state.source() + part, state.invoice(), state.base()));
    }
    assertThat(state).isEqualTo(new AllocationState(source, invoice, base));
}
```

`Partitions` and `AllocationState` are private nested test helpers in `CumulativeAllocationProperties`; they operate only on integer minor units and assert every prefix remains within all three totals.

- [ ] **Step 2: Verify tests fail before money implementation**

Run: `cd backend && ./mvnw -Dtest='FxServiceTest,CumulativeAllocationProperties,ExchangeRateRepositoryIntegrationTest' test`
Expected: FAIL on missing money and FX types.

- [ ] **Step 3: Implement decimal conversion and exact final branches**

```java
public record CumulativeTarget(long invoiceMinor, long baseMinor) {
    static CumulativeTarget calculate(long sourceTotal, long invoiceTotal,
                                      long baseTotal, long cumulativeSource) {
        if (cumulativeSource == sourceTotal) {
            return new CumulativeTarget(invoiceTotal, baseTotal);
        }
        return new CumulativeTarget(
                MoneyMath.ratio(invoiceTotal, cumulativeSource, sourceTotal),
                MoneyMath.ratio(baseTotal, cumulativeSource, sourceTotal));
    }
}
```

`MoneyMath.ratio` uses `BigDecimal` from integer/decimal text and `HALF_EVEN`; `FxService` stores `1 USD = R CAD` with scale 12. Repository selection is latest `effectiveDate <= tenantLocalDate`. Reject duplicate/backdated daily versions, overflow, missing rate, and required converted totals below one minor unit.

- [ ] **Step 4: Verify formula, boundaries, and tenant filtering**

Run: `cd backend && ./mvnw -Dtest='FxServiceTest,CumulativeAllocationProperties,ExchangeRateRepositoryIntegrationTest' test`
Expected: PASS including USD/CAD directions, HALF_EVEN boundaries, exact final partitions, zero-base rejection, and two-tenant date isolation.

- [ ] **Step 5: Commit**

```bash
git add backend/src/main backend/src/test
git commit -m "feat: add deterministic daily FX arithmetic"
```

### Task 5: Accounts and vendors

**Files:**
- Create: `backend/src/main/java/com/freightpay/account/domain/entity/Account.java`, `AccountType.java`, `AccountPurpose.java`
- Create: `backend/src/main/java/com/freightpay/account/domain/repository/AccountRepository.java`
- Create: `backend/src/main/java/com/freightpay/account/domain/command/CreateAccountCommand.java`, `ArchiveAccountCommand.java`
- Create: `backend/src/main/java/com/freightpay/account/domain/query/AccountQueryService.java`
- Create: `backend/src/main/java/com/freightpay/account/domain/service/AccountService.java`
- Create: `backend/src/main/java/com/freightpay/account/infra/graphql/AccountGraphqlController.java`
- Create: `backend/src/main/java/com/freightpay/vendor/domain/entity/Vendor.java`
- Create: `backend/src/main/java/com/freightpay/vendor/domain/repository/VendorRepository.java`
- Create: `backend/src/main/java/com/freightpay/vendor/domain/command/CreateVendorCommand.java`, `UpdateVendorCommand.java`, `ArchiveVendorCommand.java`
- Create: `backend/src/main/java/com/freightpay/vendor/domain/query/VendorQueryService.java`
- Create: `backend/src/main/java/com/freightpay/vendor/domain/service/VendorService.java`, `VendorSnapshot.java`
- Create: `backend/src/main/java/com/freightpay/vendor/infra/graphql/VendorGraphqlController.java`
- Create: `backend/src/main/resources/graphql/accounts.graphqls`, `vendors.graphqls`, `common.graphqls`
- Create: `backend/src/test/java/com/freightpay/account/domain/command/AccountCommandsIntegrationTest.java`
- Create: `backend/src/test/java/com/freightpay/vendor/domain/command/VendorCommandsIntegrationTest.java`
- Create: `backend/src/test/java/com/freightpay/account/infra/graphql/AccountGraphqlIntegrationTest.java`

**Interfaces:**
- Produces: account mutation commands, `AccountService.requirePostable`, and cursor queries; derived balance arrives with the ledger in Task 6.
- Produces: vendor mutation commands, cursor queries, and `VendorService.snapshot`.

- [ ] **Step 1: Write tenant, uniqueness, archive, and authorization tests**

```java
@Test
void accountCurrencyCannotChangeAfterFirstEntry() {
    Account account = fixtures.usedAccount(TENANT_A, Currency.USD);
    assertThatThrownBy(() -> accountService.changeCurrency(account.id(), Currency.CAD))
            .isInstanceOf(ImmutableFinancialFieldException.class);
}

@Test
void vendorExternalReferenceIsUniqueOnlyWithinTenant() {
    tenantExecution.inTenant(TENANT_A, ADMIN_A, () -> vendorService.create(command("CARRIER-7")));
    tenantExecution.inTenant(TENANT_B, ADMIN_B, () -> vendorService.create(command("CARRIER-7")));
    tenantExecution.inTenant(TENANT_A, ADMIN_A, () ->
            assertThatThrownBy(() -> vendorService.create(command("CARRIER-7")))
                    .isInstanceOf(ConflictException.class));
}
```

- [ ] **Step 2: Run focused tests and verify missing modules**

Run: `cd backend && ./mvnw -Dtest='AccountServiceIntegrationTest,VendorServiceIntegrationTest,AccountGraphqlTest' test`
Expected: FAIL because account/vendor services and schema are absent.

- [ ] **Step 3: Implement domain rules and GraphQL adapters**

Use tenant-leading unique constraints `(tenant_id, code)` and `(tenant_id, external_reference_normalized)`. Normalize vendor invoice-facing references with Unicode NFKC, trim, whitespace collapse, and locale-independent uppercase. Archive instead of deleting referenced rows. GraphQL mutations return typed payload plus `correlationId`; every list is cursor-paginated.

- [ ] **Step 4: Verify service and GraphQL contracts**

Run: `cd backend && ./mvnw -Dtest='AccountServiceIntegrationTest,VendorServiceIntegrationTest,AccountGraphqlTest' test`
Expected: PASS for role checks, cross-tenant non-disclosure, uniqueness, archival, account currency/type immutability, and money string scalars.

- [ ] **Step 5: Commit**

```bash
git add backend/src/main backend/src/test
git commit -m "feat: add accounts and vendor masters"
```

### Task 6: Append-only ledger and idempotent manual journals

**Files:**
- Create: `backend/src/main/resources/db/migration/V3__ledger.sql`
- Create: `backend/src/main/java/com/freightpay/ledger/domain/entity/Journal.java`, `JournalEntry.java`, `JournalType.java`, `EntrySide.java`
- Create: `backend/src/main/java/com/freightpay/ledger/domain/repository/JournalRepository.java`, `JournalEntryRepository.java`
- Create: `backend/src/main/java/com/freightpay/ledger/domain/service/PostingDraft.java`, `PostingLine.java`, `LedgerPostingService.java`, `LedgerMath.java`
- Create: `backend/src/main/java/com/freightpay/ledger/domain/command/PostManualJournalCommand.java`
- Create: `backend/src/main/java/com/freightpay/ledger/domain/query/LedgerQueryService.java`, `JournalQueryService.java`
- Create: `backend/src/main/java/com/freightpay/ledger/infra/graphql/LedgerGraphqlController.java`
- Create: `backend/src/main/resources/graphql/ledger.graphqls`
- Create: `backend/src/test/java/com/freightpay/ledger/domain/service/LedgerPostingServiceIntegrationTest.java`, `LedgerMathProperties.java`
- Create: `backend/src/test/java/com/freightpay/ledger/domain/command/PostManualJournalCommandIntegrationTest.java`
- Create: `backend/src/test/java/com/freightpay/ledger/infra/graphql/LedgerGraphqlIntegrationTest.java`

**Interfaces:**
- Produces: `Journal LedgerPostingService.post(PostingDraft)`; callers provide native and exact shared base amounts.
- Produces: `ManualJournalResult PostManualJournalCommand.execute(PostManualJournalCommandData)`.
- Produces: `AccountBalance LedgerQueryService.balance(Long)` derived from entries.

- [ ] **Step 1: Write balance, immutability, and idempotency tests**

```java
@Test
void changedManualPayloadCannotReuseClientReference() {
    ManualJournalResult first = service.post(command("OPS-2026-001", 10_000));
    assertThat(service.post(command("OPS-2026-001", 10_000)).journalId())
            .isEqualTo(first.journalId());
    assertThatThrownBy(() -> service.post(command("OPS-2026-001", 10_001)))
            .isInstanceOf(IdempotencyConflictException.class);
}

@Property
void everyGeneratedJournalBalances(@ForAll("postingDrafts") PostingDraft draft) {
    Journal journal = LedgerPostingService.validateAndBuild(draft);
    assertThat(journal.baseDebits()).isEqualTo(journal.baseCredits());
}
```

- [ ] **Step 2: Verify ledger tests fail**

Run: `cd backend && ./mvnw -Dtest='LedgerPostingServiceTest,ManualJournalIntegrationTest,LedgerBalanceProperties' test`
Expected: FAIL because journals, posting engine, and migration are absent.

- [ ] **Step 3: Implement the only journal persistence gateway**

```java
public record PostingLine(Long accountId, EntrySide side, long nativeAmountMinor,
                          Currency nativeCurrency, long baseAmountMinor,
                          Currency baseCurrency, Long rateVersionId, BigDecimal rateValue) {
    public PostingLine {
        if (nativeAmountMinor <= 0 || baseAmountMinor <= 0) {
            throw new AmountBelowMinimumEffectException();
        }
    }
}
```

`LedgerPostingService` rejects fewer than two lines, inactive/cross-tenant accounts, native currency mismatch, non-positive sides, duplicate business references, and unequal base totals. Manual journals are Admin-only, exactly two distinct accounts, same currency/amount, non-future tenant-local date, daily-rate converted when needed, and fingerprinted under `(tenant_id, client_reference)`. PostgreSQL triggers reject `UPDATE` and `DELETE` on journal/entry rows. Derived native and base balances use debit-minus-credit for Asset/Expense and credit-minus-debit for Liability/Revenue/Equity.

- [ ] **Step 4: Verify posting, replay, and derived balances**

Run: `cd backend && ./mvnw -Dtest='LedgerPostingServiceTest,ManualJournalIntegrationTest,LedgerBalanceProperties' test`
Expected: PASS with no mutable balance field, one journal for identical retry, conflict for mismatch, and exact debit/credit aggregation.

- [ ] **Step 5: Commit**

```bash
git add backend/src/main backend/src/test
git commit -m "feat: implement append only ledger"
```

### Task 7: Invoice drafts, send-time locks, and overdue projection

**Files:**
- Create: `backend/src/main/resources/db/migration/V4__invoices.sql`
- Create: `backend/src/main/java/com/freightpay/invoice/domain/entity/Invoice.java`, `InvoiceLine.java`, `InvoiceState.java`, `InvoiceViewStatus.java`
- Create: `backend/src/main/java/com/freightpay/invoice/domain/repository/InvoiceRepository.java`, `InvoiceLineRepository.java`
- Create: `backend/src/main/java/com/freightpay/invoice/domain/command/CreateInvoiceDraftCommand.java`, `UpdateInvoiceDraftCommand.java`, `SendInvoiceCommand.java`
- Create: `backend/src/main/java/com/freightpay/invoice/domain/service/InvoiceDraftService.java`, `InvoiceStatusPolicy.java`
- Create: `backend/src/main/java/com/freightpay/invoice/domain/query/InvoiceQueryService.java`
- Create: `backend/src/main/java/com/freightpay/invoice/infra/graphql/InvoiceGraphqlController.java`
- Create: `backend/src/main/resources/graphql/invoices.graphqls`
- Create: `backend/src/test/java/com/freightpay/invoice/domain/command/InvoiceLifecycleIntegrationTest.java`
- Create: `backend/src/test/java/com/freightpay/invoice/domain/service/InvoiceStatusPolicyTest.java`
- Create: `backend/src/test/java/com/freightpay/invoice/infra/graphql/InvoiceGraphqlIntegrationTest.java`

**Interfaces:**
- Produces: `MutationResult<Invoice>` from create, update, and send commands.
- Persists invoice, settlement, and base totals used by payments and refunds.
- Produces: `findLockedById(Long)` with `PESSIMISTIC_WRITE` and automatic tenant filtering.

- [ ] **Step 1: Write send atomicity and snapshot tests**

```java
@Test
void sendFreezesSnapshotAndPostsOneBalancedJournal() {
    Invoice draft = fixtures.cadInvoiceWithUsdSettlement(13_500);
    SentInvoice sent = service.send(draft.id());
    assertThat(sent.rate().cadPerUsd()).isEqualByComparingTo("1.350000000000");
    assertThat(sent.settlementTotalMinor()).isEqualTo(10_000);
    assertThat(sent.journal().baseDebits()).isEqualTo(sent.journal().baseCredits());
    assertThatThrownBy(() -> draftService.update(draft.id(), changedLines()))
            .isInstanceOf(InvoiceImmutableException.class);
}

@Test
void overdueUsesTenantZoneAndInjectedClock() {
    clock.setInstant(Instant.parse("2026-07-11T04:30:00Z"));
    assertThat(query.status(invoiceDueOn(LocalDate.parse("2026-07-10")), CHICAGO))
            .isEqualTo(InvoiceViewStatus.SENT);
    assertThat(query.status(invoiceDueOn(LocalDate.parse("2026-07-10")), TORONTO))
            .isEqualTo(InvoiceViewStatus.OVERDUE);
}
```

- [ ] **Step 2: Verify invoice tests fail**

Run: `cd backend && ./mvnw -Dtest='InvoiceLifecycleIntegrationTest,InvoiceStatusPolicyTest,InvoiceGraphqlIntegrationTest' test`
Expected: FAIL on missing invoice model and schema.

- [ ] **Step 3: Implement draft/send state machine**

Invoice number normalization is Unicode NFKC, trimmed, whitespace-collapsed, and uppercase, unique at `(tenant_id, vendor_id, normalized_number)`. Draft lines use quantity scale 4 and unit-price minor units. Send locks/reloads the draft, resolves daily rate by tenant-local date, calculates persisted line/native/base totals cumulatively, rejects zero settlement/base conversions, snapshots vendor and FX, posts expense debits plus one AP credit, and changes `DRAFT` to `SENT` in one transaction.

- [ ] **Step 4: Verify lifecycle and rollback**

Run: `cd backend && ./mvnw -Dtest='InvoiceLifecycleIntegrationTest,InvoiceStatusPolicyTest,InvoiceGraphqlIntegrationTest' test`
Expected: PASS for unique vendor invoice number, invalid line rejection, send replay, immutable sent fields, failed-post rollback, daily-rate lock, and derived Overdue.

- [ ] **Step 5: Commit**

```bash
git add backend/src/main backend/src/test
git commit -m "feat: add invoice posting lifecycle"
```

### Task 8: Concurrent idempotent payments and signed webhook

**Files:**
- Create: `backend/src/main/resources/db/migration/V5__payments.sql`
- Create: `backend/src/main/java/com/freightpay/payment/domain/entity/Payment.java`, `PaymentApplication.java`, `PaymentOutcome.java`
- Create: `backend/src/main/java/com/freightpay/payment/domain/repository/PaymentRepository.java`, `PaymentApplicationRepository.java`
- Create: `backend/src/main/java/com/freightpay/payment/domain/command/ApplyPaymentCommand.java`
- Create: `backend/src/main/java/com/freightpay/payment/domain/service/PaymentService.java`, `PaymentProcessingTransaction.java`, `PaymentRecoveryService.java`
- Create: `backend/src/main/java/com/freightpay/payment/infra/graphql/PaymentGraphqlController.java`
- Create: `backend/src/main/java/com/freightpay/webhook/domain/entity/WebhookEvent.java`, `WebhookConfiguration.java`
- Create: `backend/src/main/java/com/freightpay/webhook/infra/security/HmacVerifier.java`, `WebhookSecretCipher.java`
- Create: `backend/src/main/java/com/freightpay/webhook/infra/http/PaymentWebhookController.java`
- Create: `backend/src/main/resources/graphql/payments.graphqls`, `webhooks.graphqls`
- Create: `backend/src/test/java/com/freightpay/payment/PaymentServiceIntegrationTest.java`
- Create: `backend/src/test/java/com/freightpay/payment/PaymentConcurrencyIntegrationTest.java`
- Create: `backend/src/test/java/com/freightpay/payment/infra/graphql/PaymentGraphqlIntegrationTest.java`
- Create: `backend/src/test/java/com/freightpay/webhook/infra/http/PaymentWebhookControllerIntegrationTest.java`

**Interfaces:**
- Produces: `PaymentResult PaymentService.apply(PaymentAttempt)` shared by GraphQL simulation and REST webhook.
- Produces: durable Applied/Rejected/replayed outcomes and `IDEMPOTENCY_CONFLICT` for fingerprint mismatch.

- [ ] **Step 1: Write deterministic race and webhook-auth tests**

```java
@Test
void concurrentOverageRejectsLaterRequestInFull() throws Exception {
    RaceResult result = raceHarness.applyTogether(payment(8_000), payment(4_000));
    assertThat(result.appliedSettlementTotal()).isIn(4_000L, 8_000L);
    assertThat(result.outcomes()).containsExactlyInAnyOrder(APPLIED, OVERPAYMENT);
    assertThat(result.journalCount()).isEqualTo(1);
}

@Test
void identicalWebhookReplayReturnsOneEffect() {
    WebhookResponse first = postSigned(EVENT_ID, PAYMENT_BODY);
    WebhookResponse second = postSigned(EVENT_ID, PAYMENT_BODY);
    assertThat(first.status()).isEqualTo(200);
    assertThat(second.replayed()).isTrue();
    assertThat(fixtures.paymentJournalCount(PROVIDER_PAYMENT_ID)).isEqualTo(1);
}
```

- [ ] **Step 2: Verify payment tests fail**

Run: `cd backend && ./mvnw -Dtest='PaymentServiceIntegrationTest,PaymentConcurrencyIntegrationTest,PaymentGraphqlIntegrationTest,PaymentWebhookControllerIntegrationTest' test`
Expected: FAIL because payment, locking, and webhook modules are absent.

- [ ] **Step 3: Implement lock-then-recalculate payment processing**

Within one transaction: resolve durable event/payment identity; compare SHA-256 fingerprint; lock invoice `PESSIMISTIC_WRITE`; validate state, locked settlement currency, source Asset account, and cumulative net settlement; calculate invoice/base target differences; terminally persist overpayment/below-minimum rejection; or persist application, debit AP, credit Cash, update `PAID` only at zero outstanding, audit, and commit. A uniqueness conflict rolls back and performs one fresh read-only recovery transaction.

Webhook HMAC input is `v1:{unixTimestamp}:{eventId}:{exactRawBody}`. Resolve candidate config by public key under a root lookup boundary, enforce five-minute UTC replay window and bounded strict JSON, compare HMAC in constant time, then enter tenant execution.

Admin-only secret rotation returns the new plaintext secret once, stores AES-256-GCM ciphertext under an environment-supplied master key, retains the prior secret for a 15-minute overlap, and audits rotation without secret material. Webhook limits use public tenant key plus source IP and return `429` before financial processing.

- [ ] **Step 4: Repeatedly verify all race outcomes**

Run: `cd backend && ./mvnw -Dtest='PaymentServiceIntegrationTest,PaymentConcurrencyIntegrationTest,PaymentGraphqlIntegrationTest,PaymentWebhookControllerIntegrationTest' -Dsurefire.rerunFailingTestsCount=2 test`
Expected: PASS for 8k/4k overage race, two full-payment race, identical event race, two event IDs/one provider payment, mismatch conflict, lost response replay, signature failures, and cross-tenant identity reuse.

- [ ] **Step 5: Commit**

```bash
git add backend/src/main backend/src/test
git commit -m "feat: process idempotent concurrent payments"
```

### Task 9: Balanced partial refunds and payment-after-refund settlement

**Files:**
- Create: `backend/src/main/resources/db/migration/V6__refunds.sql`
- Create: `backend/src/main/java/com/freightpay/refund/domain/entity/Refund.java`, `RefundOutcome.java`
- Create: `backend/src/main/java/com/freightpay/refund/domain/repository/RefundRepository.java`
- Create: `backend/src/main/java/com/freightpay/refund/domain/command/CreateRefundCommand.java`
- Create: `backend/src/main/java/com/freightpay/refund/domain/service/RefundService.java`, `RefundProcessingTransaction.java`, `RefundRecoveryService.java`
- Create: `backend/src/main/java/com/freightpay/refund/infra/graphql/RefundGraphqlController.java`
- Create: `backend/src/main/resources/graphql/refunds.graphqls`
- Create: `backend/src/test/java/com/freightpay/refund/domain/service/RefundAllocationProperties.java`
- Create: `backend/src/test/java/com/freightpay/refund/RefundServiceIntegrationTest.java`
- Create: `backend/src/test/java/com/freightpay/refund/RefundConcurrencyIntegrationTest.java`
- Create: `backend/src/test/java/com/freightpay/refund/infra/graphql/RefundGraphqlIntegrationTest.java`

**Interfaces:**
- Produces: `RefundResult RefundService.create(CreateRefundCommand)`.
- Consumes: original applied payment amounts/snapshot and invoice/payment locks.
- Produces: net settlement aggregates consumed by subsequent payments.

- [ ] **Step 1: Write refund partition and race tests**

```java
@Property
void refundPartitionsReverseOriginalExactly(@ForAll("refundCases") RefundCase value) {
    RefundState state = RefundState.empty();
    for (long part : value.partition()) {
        state = state.apply(value.allocate(state, part));
    }
    assertThat(state.principal()).isEqualTo(value.paymentPrincipal());
    assertThat(state.invoice()).isEqualTo(value.appliedInvoice());
    assertThat(state.base()).isEqualTo(value.appliedBase());
}

@Test
void refundThenNewPaymentCanSettleExactly() {
    Payment applied = fixtures.crossCurrencyPaymentSettlingInvoice();
    refundService.create(refund(applied.id(), 3_333));
    PaymentResult refill = paymentService.apply(replacementPayment(3_333));
    assertThat(refill.invoiceOutstandingMinor()).isZero();
}
```

- [ ] **Step 2: Verify refund tests fail**

Run: `cd backend && ./mvnw -Dtest='RefundAllocationProperties,RefundServiceIntegrationTest,RefundConcurrencyIntegrationTest' test`
Expected: FAIL because refund records and service do not exist.

- [ ] **Step 3: Implement original-rate cumulative reversals**

Only Admin may refund. Resolve idempotency; lock payment then invoice; aggregate successful prior refunds; reject excess in full with durable outcome; calculate target cumulative invoice/base reversal from original payment totals with exact full-refund branch; debit original Cash, credit original AP, persist original daily rate snapshot, reopen `PAID` to `SENT`, and commit audit atomically. Archived original accounts are allowed only through this reversal service.

- [ ] **Step 4: Verify partial/full/refund races**

Run: `cd backend && ./mvnw -Dtest='RefundAllocationProperties,RefundServiceIntegrationTest,RefundConcurrencyIntegrationTest' test`
Expected: PASS for full and arbitrary partial partitions, original-rate use after a new daily version, identical replay, mismatch, concurrent excess, payment/refund race, archived-account reversal, reopening, and exact refill.

- [ ] **Step 5: Commit**

```bash
git add backend/src/main backend/src/test
git commit -m "feat: add balanced cumulative refunds"
```

### Task 10: Audit, dashboard, GraphQL error contract, and architecture enforcement

**Files:**
- Modify: `backend/src/main/java/com/freightpay/audit/AuditEvent.java`, `AuditService.java`
- Create: `backend/src/main/java/com/freightpay/audit/AuditGraphqlController.java`
- Create: `backend/src/main/java/com/freightpay/identity/UserAdministrationService.java`, `UserGraphqlController.java`, `ActivationToken.java`
- Create: `backend/src/main/java/com/freightpay/dashboard/DashboardQueryService.java`, `DashboardGraphqlController.java`
- Create: `backend/src/main/java/com/freightpay/shared/error/DomainException.java`, `ErrorCode.java`, `GraphqlExceptionResolver.java`
- Create: `backend/src/main/java/com/freightpay/shared/pagination/Cursor.java`, `Connection.java`
- Create: `backend/src/main/resources/graphql/dashboard.graphqls`, `audit.graphqls`, `users.graphqls`
- Create: `backend/src/test/java/com/freightpay/architecture/ModuleArchitectureTest.java`
- Create: `backend/src/test/java/com/freightpay/dashboard/DashboardIntegrationTest.java`
- Create: `backend/src/test/java/com/freightpay/shared/error/GraphqlErrorContractTest.java`

**Interfaces:**
- Produces: stable GraphQL extensions `{code, correlationId, fieldErrors}`.
- Produces: cursor connections and tenant-filtered dashboard/audit queries.

- [ ] **Step 1: Write architecture and error-contract tests**

```java
@ArchTest
static final ArchRule repositoriesAreTenantSafe = classes()
        .that().haveSimpleNameEndingWith("Repository")
        .and().resideOutsideOfPackage("..tenancy..")
        .should().beAssignableTo(FreightPayRepository.class);

@Test
void crossTenantLookupLooksLikeMissingResource() {
    GraphQlTester.Response response = executeAs(TENANT_B, invoiceQuery(TENANT_A_INVOICE));
    response.errors().satisfy(error -> assertThat(error.getExtensions().get("code"))
            .isEqualTo("NOT_FOUND"));
}
```

- [ ] **Step 2: Verify cross-cutting tests fail**

Run: `cd backend && ./mvnw -Dtest='ModuleArchitectureTest,DashboardIntegrationTest,GraphqlErrorContractTest' test`
Expected: FAIL because architecture rules, dashboard, and error resolver are absent.

- [ ] **Step 3: Implement stable read/error surfaces**

Map domain exceptions to the approved stable codes without leaking persistence details. Generate a correlation ID at the request boundary and include it in logs/responses. Dashboard computes outstanding, overdue, due soon, payment/refund volume, USD/CAD exposure, priority invoices, and recent activity with tenant-leading bounded queries. Audit rows are append-only and sanitized. ArchUnit prohibits controller-to-repository calls, cross-module entity mutation, native-query annotations, and non-tenant repositories.

`inviteUser` creates a tenant membership plus a 32-byte one-time activation secret stored only as SHA-256, valid for 24 hours. The mutation returns the activation URL once because outbound email is outside scope; `/auth/activate` accepts the secret and new password. Role changes revoke active refresh-session families so they take effect immediately.

- [ ] **Step 4: Run complete backend verification**

Run: `cd backend && ./mvnw verify`
Expected: PASS unit, property, GraphQL, PostgreSQL, concurrency, architecture, Spotless, Enforcer, and JaCoCo checks.

Run: `cd backend && ./mvnw -Pmutation org.pitest:pitest-maven:mutationCoverage`
Expected: PASS the configured mutation threshold for money, cumulative allocation, ledger validation, invoice status, payment overage, and refund caps.

- [ ] **Step 5: Commit**

```bash
git add backend/src/main backend/src/test backend/pom.xml
git commit -m "feat: complete backend query and audit surfaces"
```

### Task 11: Frontend design system, authenticated shell, and API wake-up state

**Files:**
- Create: `frontend/src/styles/tokens.css`, `reset.css`, `global.css`
- Create: `frontend/src/app/router.tsx`, `apollo.ts`, `session.tsx`, `auth-api.ts`
- Create: `frontend/src/components/AppShell.tsx`, `Sidebar.tsx`, `Topbar.tsx`, `PageHeader.tsx`
- Create: `frontend/src/components/Button.tsx`, `Card.tsx`, `DataTable.tsx`, `Money.tsx`, `StatusBadge.tsx`, `Dialog.tsx`, `FormField.tsx`, `AsyncBoundary.tsx`
- Create: `frontend/src/features/auth/LoginPage.tsx`, `TenantSelectPage.tsx`, `ProtectedRoute.tsx`
- Create: `frontend/src/features/dashboard/DashboardPage.tsx`
- Create: `frontend/src/app/router.test.tsx`, `frontend/src/features/auth/LoginPage.test.tsx`, `frontend/src/components/AppShell.test.tsx`

**Interfaces:**
- Produces: in-memory access-token session with HttpOnly refresh-cookie recovery.
- Produces: role-aware router and reusable accessible financial components.

- [ ] **Step 1: Write shell, login, and accessibility tests**

```tsx
it("shows every finance navigation destination for an Admin", async () => {
  renderApp({ role: "AP_ADMIN", route: "/dashboard" });
  for (const name of ["Dashboard", "Invoices", "Payments", "Vendors", "Ledger",
    "Accounts", "FX Rates", "Users", "Audit Log"]) {
    expect(screen.getByRole("link", { name })).toBeVisible();
  }
  expect(await axe(document.body)).toHaveNoViolations();
});

it("recovers a session through refresh without storing tokens", async () => {
  server.use(refreshReturnsAccessToken());
  renderApp({ route: "/dashboard" });
  expect(await screen.findByText("Outstanding payables")).toBeVisible();
  expect(localStorage.getItem("accessToken")).toBeNull();
});
```

- [ ] **Step 2: Verify frontend shell tests fail**

Run: `cd frontend && npm test -- --run src/app/router.test.tsx src/features/auth/LoginPage.test.tsx src/components/AppShell.test.tsx`
Expected: FAIL because routing, session, and components are absent.

- [ ] **Step 3: Implement original FreightPay console styling**

Use CSS custom properties with deep navy `#0B172A`, sidebar `#101F36`, cyan `#23C7D9`, canvas `#F5F7FA`, ink `#172033`, success `#16866A`, warning `#B36A13`, and danger `#C2414B`. Use `Inter` fallback system fonts and tabular numerals. Sidebar is 248 px desktop-first, collapses below 960 px, active routes use cyan edge and tinted background, and content uses dense white cards/tables without copying UltraShip branding or assets.

Session bootstrap calls `/auth/refresh` with credentials, keeps access JWT only in React memory, sends Bearer headers through Apollo, retries one unauthenticated operation after refresh, and routes to login on refresh failure. Render cold starts display “Waking FreightPay services” with readiness retry and elapsed status.

- [ ] **Step 4: Verify shell behavior and accessibility**

Run: `cd frontend && npm test -- --run src/app/router.test.tsx src/features/auth/LoginPage.test.tsx src/components/AppShell.test.tsx`
Expected: PASS for login, tenant selection, refresh recovery, role navigation, keyboard focus, wake-up/error states, and axe scans.

- [ ] **Step 5: Commit**

```bash
git add frontend
git commit -m "feat: build FreightPay console foundation"
```

### Task 12: Invoice, account, vendor, and ledger workflows

**Files:**
- Create: `frontend/src/graphql/accounts.graphql`, `vendors.graphql`, `ledger.graphql`, `invoices.graphql`
- Create: `frontend/src/features/accounts/AccountsPage.tsx`, `AccountForm.tsx`
- Create: `frontend/src/features/vendors/VendorsPage.tsx`, `VendorForm.tsx`
- Create: `frontend/src/features/ledger/LedgerPage.tsx`, `JournalDetailDrawer.tsx`, `ManualJournalDialog.tsx`
- Create: `frontend/src/features/invoices/InvoicesPage.tsx`, `InvoiceEditorPage.tsx`, `InvoiceDetailPage.tsx`, `SendInvoiceDialog.tsx`
- Create: `frontend/src/features/invoices/InvoiceEditorPage.test.tsx`
- Create: `frontend/src/features/ledger/ManualJournalDialog.test.tsx`

**Interfaces:**
- Consumes: generated GraphQL types; no authoritative client arithmetic.
- Produces: complete create-account/vendor, post-manual-journal, create/edit/send-invoice evaluator flows.

- [ ] **Step 1: Write financial form tests**

```tsx
it("waits for send confirmation before showing Sent", async () => {
  const user = userEvent.setup();
  const deferred = mockDeferredSendInvoice();
  renderApp({ route: "/invoices/inv-draft" });
  await user.click(screen.getByRole("button", { name: "Send invoice" }));
  await user.click(screen.getByRole("button", { name: "Post invoice" }));
  expect(screen.getByText("Posting invoice…")).toBeVisible();
  expect(screen.queryByText("Sent", { selector: "[data-status]" })).not.toBeInTheDocument();
  deferred.resolve(sentInvoiceFixture());
  expect(await screen.findByText("Sent", { selector: "[data-status]" })).toBeVisible();
});
```

- [ ] **Step 2: Verify workflow tests fail**

Run: `cd frontend && npm test -- --run src/features/invoices/InvoiceEditorPage.test.tsx src/features/ledger/ManualJournalDialog.test.tsx`
Expected: FAIL because financial screens and operations are absent.

- [ ] **Step 3: Implement dense evaluator workflows**

Invoices page provides status/vendor/currency/date filters, outstanding and locked-rate columns, cursor pagination, empty/error states, and “New invoice”. Editor uses vendor, number, invoice/settlement currencies, dates, notes, dynamic lines, expense accounts, and server-returned totals. Send confirmation previews expense debits, AP credit, daily rate, settlement total, base total, and immutable fields.

Ledger page shows journal type/reference/effective date/debits/credits and derived balance labels. Admin manual dialog accepts reference, debit, credit, amount, currency, date, description; account choices filter by currency and the mutation result alone confirms success. Operator/Auditor see read-only tables.

- [ ] **Step 4: Verify workflows and production build**

Run: `cd frontend && npm run check`
Expected: PASS unit/accessibility tests, generated-operation typecheck, lint, and Vite production build.

- [ ] **Step 5: Commit**

```bash
git add frontend
git commit -m "feat: add invoice and ledger workflows"
```

### Task 13: Payment, refund, FX, user, audit, and dashboard workflows

**Files:**
- Create: `frontend/src/graphql/dashboard.graphql`, `payments.graphql`, `refunds.graphql`, `fx.graphql`, `users.graphql`, `audit.graphql`
- Create: `frontend/src/features/dashboard/KpiGrid.tsx`, `PriorityInvoices.tsx`, `RecentActivity.tsx`
- Create: `frontend/src/features/payments/PaymentsPage.tsx`, `PaymentDetailPage.tsx`, `SimulatePaymentDialog.tsx`
- Create: `frontend/src/features/refunds/RefundDialog.tsx`
- Create: `frontend/src/features/fx/FxRatesPage.tsx`, `CreateRateDialog.tsx`
- Create: `frontend/src/features/users/UsersPage.tsx`
- Create: `frontend/src/features/audit/AuditPage.tsx`
- Create: `frontend/src/features/payments/PaymentDetailPage.test.tsx`
- Create: `frontend/src/features/refunds/RefundDialog.test.tsx`
- Create: `frontend/src/features/fx/FxRatesPage.test.tsx`

**Interfaces:**
- Produces: UI demonstrations of idempotent replay, full overpayment rejection, partial refunds, locked settlement/rate, role denial, and audit evidence.

- [ ] **Step 1: Write edge-case presentation tests**

```tsx
it("labels an identical payment response as a replay", async () => {
  const user = userEvent.setup();
  server.use(simulatePaymentReturns({ status: "APPLIED", replayed: true }));
  renderApp({ route: "/payments" });
  await simulatePayment(user);
  expect(await screen.findByText("No new financial effect" )).toBeVisible();
  expect(screen.getByText("Idempotent replay")).toBeVisible();
});

it("fixes refund currency and previews reopened outstanding", async () => {
  const user = userEvent.setup();
  renderApp({ route: "/payments/pay-cross-currency" });
  await user.click(screen.getByRole("button", { name: "Create refund" }));
  expect(screen.getByLabelText("Currency")).toHaveValue("USD");
  expect(screen.getByLabelText("Currency")).toBeDisabled();
  expect(screen.getByText("Invoice will reopen with CAD 45.00 outstanding")).toBeVisible();
});
```

- [ ] **Step 2: Verify edge-case tests fail**

Run: `cd frontend && npm test -- --run src/features/payments/PaymentDetailPage.test.tsx src/features/refunds/RefundDialog.test.tsx src/features/fx/FxRatesPage.test.tsx`
Expected: FAIL because payment/refund/FX screens are absent.

- [ ] **Step 3: Implement remaining console surfaces**

Dashboard displays outstanding, overdue, due-soon, payment/refund volume, exposure, priority queue, and recent activity. Payment detail links source/applied/base amounts, invoice, source account, journal, rate, event identities, and outcomes. Refund dialog fixes source/currency/rate and previews reversal. FX page uses daily versions with “Locked when invoice sent” explanation and no edit/delete. Users and Audit are role-aware and paginated. Every mutation shows server correlation ID and avoids optimistic success.

- [ ] **Step 4: Run full frontend quality gate**

Run: `cd frontend && npm run check`
Expected: PASS all component, interaction, accessibility, type, lint, and build checks.

- [ ] **Step 5: Commit**

```bash
git add frontend
git commit -m "feat: complete financial console workflows"
```

### Task 14: Seeded local stack and browser end-to-end acceptance

**Files:**
- Create: `backend/src/main/java/com/freightpay/bootstrap/DemoDataSeeder.java`
- Create: `compose.yaml`, `ops/postgres/init.sql`
- Create: `frontend/playwright.config.ts`
- Create: `frontend/e2e/auth.spec.ts`, `invoice-payment-refund.spec.ts`, `tenant-isolation.spec.ts`, `roles.spec.ts`, `accessibility.spec.ts`
- Create: `scripts/dev-up.sh`, `scripts/dev-down.sh`, `scripts/verify.sh`

**Interfaces:**
- Produces: idempotent two-tenant demo data and one-command local evaluator environment.

- [ ] **Step 1: Write evaluator-path browser tests**

```ts
test("invoice to payment replay to refund keeps ledger balanced", async ({ page }) => {
  await login(page, "admin@northstar.freightpay.demo", "FreightPay!2026");
  const invoice = await createAndSendCrossCurrencyInvoice(page);
  await applyPartialPayment(page, invoice, 6_000, "demo-pay-1");
  await replayPayment(page, "demo-pay-1");
  await expect(page.getByText("No new financial effect")).toBeVisible();
  await refundPayment(page, "demo-pay-1", 2_000, "demo-refund-1");
  await expectBalancedLinkedJournals(page, 3);
});
```

- [ ] **Step 2: Run end-to-end tests and verify local stack is absent**

Run: `docker compose up -d --build && cd frontend && npm run e2e`
Expected: FAIL before Compose services, seed data, and browser tests are wired.

- [ ] **Step 3: Implement idempotent seed and local orchestration**

Seed two tenants (`America/Chicago` USD base and `America/Toronto` CAD base), Admin/Operator/Auditor memberships, USD/CAD Asset/AP/Expense accounts, vendors, daily rates 1.35 and 1.40, and Draft/Sent/Paid/partial/Overdue/refunded examples. Hash demo passwords through the production Argon2 encoder. Seed runs only when `FREIGHTPAY_DEMO_SEED=true` and upserts by stable public references.

Compose starts PostgreSQL 17, backend, and frontend with health checks. `scripts/verify.sh` runs backend verify, frontend check, Compose acceptance, Playwright, and teardown while preserving failure logs.

- [ ] **Step 4: Verify full local evaluator path**

Run: `./scripts/verify.sh`
Expected: PASS login/refresh, tenant isolation, manual journal, invoice send, partial payment, exact replay, full overpayment rejection, partial refund, daily FX lock, ledger balance, role denial, and automated accessibility checks.

- [ ] **Step 5: Commit**

```bash
git add backend frontend compose.yaml ops scripts
git commit -m "test: add local acceptance environment"
```

### Task 15: Containers, CI, Render Blueprint, and submission documentation

**Files:**
- Create: `backend/Dockerfile`, `frontend/Dockerfile`, `frontend/nginx.conf`
- Create: `render.yaml`
- Create: `.github/workflows/ci.yml`, `.github/dependabot.yml`
- Create: `scripts/verify-config.sh`
- Create: `README.md`, `SECURITY.md`, `CONTRIBUTING.md`, `LICENSE`
- Create: `docs/architecture.md`, `docs/evaluator-guide.md`, `docs/api/webhook.md`
- Modify: `docs/prd/README.md`, `docs/adr/README.md`

**Interfaces:**
- Produces: reproducible CI, local instructions, public repository, and hosted evaluator URLs.

- [ ] **Step 1: Write deployment/config validation tests**

```bash
test -f backend/Dockerfile
test -f frontend/Dockerfile
test -f render.yaml
docker compose config --quiet
git diff --check
```

Run: `./scripts/verify-config.sh`
Expected: FAIL before deployment and documentation files exist.

- [ ] **Step 2: Add hardened images and CI gates**

Backend uses a multi-stage Maven build and non-root Java 21 runtime with read-only-friendly temporary directory. Frontend uses a pinned Node build and unprivileged Nginx runtime with SPA fallback, CSP, HSTS where TLS is present, and `/api` configuration injection. CI caches Maven/npm, runs backend `verify`, frontend `check`, Playwright, dependency review, CodeQL, and Trivy image/filesystem scans.

Render Blueprint defines PostgreSQL, Docker backend, and static frontend with health checks, generated JWT/webhook secrets, exact CORS URL, demo seed flag, and environment references. README documents prerequisites, one-command run, direct commands, architecture, invariants, GraphQL/webhook examples, demo credentials, hosted links, test commands, shortcuts, and “with more time” extensions.

- [ ] **Step 3: Validate documentation and deployment descriptors**

Run: `./scripts/verify-config.sh`
Expected: PASS shell syntax, Compose config, Render YAML parse, internal Markdown links, Docker builds, and whitespace checks.

Run: `./scripts/verify.sh`
Expected: PASS full backend, frontend, and browser acceptance suites from a clean build.

- [ ] **Step 4: Commit, create GitHub repository, and push**

```bash
git add .github backend frontend docs ops scripts compose.yaml render.yaml README.md SECURITY.md CONTRIBUTING.md LICENSE
git commit -m "docs: prepare FreightPay submission"
gh repo create tan2000-max/freightpay --public --source=. --remote=origin --push
```

Expected: public `tan2000-max/freightpay` repository with `main` tracking `origin/main` and green GitHub Actions.

- [ ] **Step 5: Deploy and validate the hosted evaluator**

Create the Render Blueprint from `render.yaml`, wait for database/API/UI health, run Playwright against the hosted URL, place final API/UI URLs and cold-start note in README, commit and push the link update, and verify an unauthenticated browser can reach the login page and use documented demo credentials.

```bash
PLAYWRIGHT_BASE_URL="$FREIGHTPAY_UI_URL" npm --prefix frontend run e2e:hosted
gh run list --repo tan2000-max/freightpay --limit 5
```

Expected: hosted acceptance passes and the latest CI workflow concludes successfully.

### Task 16: Final evidence and submission audit

**Files:**
- Create: `docs/verification-report.md`
- Modify: `README.md`

**Interfaces:**
- Produces: final traceable evidence from every approved acceptance criterion to an automated test or manual hosted check.

- [ ] **Step 1: Run clean-room verification**

Run: `git clean -ndx`
Expected: preview lists only reproducible build outputs; do not delete user-owned files.

Run: `./scripts/verify.sh`
Expected: PASS with recorded backend, frontend, integration, concurrency, property, architecture, accessibility, and end-to-end counts.

- [ ] **Step 2: Audit requirements and security posture**

Map each master and edge-case PRD acceptance ID to its test class/spec and record command output, commit SHA, CI URL, hosted URL, container image scan, dependency scan, and known limitations in `docs/verification-report.md`. Verify no secrets, tokens, raw webhook bodies, mutable balances, native application queries, or cross-tenant identifiers are exposed.

- [ ] **Step 3: Verify repository and hosted state**

```bash
git diff --check
git status --short
gh repo view tan2000-max/freightpay
gh run list --repo tan2000-max/freightpay --limit 5
```

Expected: clean worktree, public repository metadata, green latest workflow, and README hosted links responding successfully.

- [ ] **Step 4: Commit final evidence and push**

```bash
git add README.md docs/verification-report.md
git commit -m "docs: record submission verification"
git push origin main
```

- [ ] **Step 5: Perform final hosted smoke test**

Run: `PLAYWRIGHT_BASE_URL="$FREIGHTPAY_UI_URL" npm --prefix frontend run e2e:hosted`
Expected: PASS login, dashboard, one read-only financial drilldown, and health checks after the final deployment.

## Specification Coverage Index

| Specification area | Implemented and proved by |
|---|---|
| Authentication, tenant membership, JWT, refresh rotation | Tasks 2, 3, 10, 11, 14 |
| Hibernate `@TenantId`, safe repositories, two-tenant isolation | Tasks 2, 5–10, 14 |
| Accounts, vendors, uniqueness, archival | Tasks 4, 5, 12 |
| Append-only double-entry ledger and derived balances | Tasks 6, 10, 12, 14 |
| Admin-only idempotent manual journals | Tasks 6, 12, 14 |
| Invoice draft/send/Paid/Overdue lifecycle | Tasks 7, 12, 14 |
| Concurrent payments, duplicate webhooks, overpayment rejection | Tasks 8, 13, 14 |
| Full/partial balanced refunds and races | Tasks 9, 13, 14 |
| Daily USD/CAD versions, locked settlement currency/rate, exact remainders | Tasks 4, 6–9, 13, 14 |
| GraphQL, REST auth, webhook, stable errors, pagination | Tasks 3, 5–10 |
| Dashboard, users, audit, role-specific console | Tasks 10–14 |
| Local run, CI, security scans, hosted UI, evaluator documentation | Tasks 14–16 |
