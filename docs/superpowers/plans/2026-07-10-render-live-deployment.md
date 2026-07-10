# FreightPay Render Live Deployment Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Publish FreightPay as one real React/Spring Boot service backed by Render PostgreSQL in Oregon, with six seeded reviewer identities across two isolated tenants and a README that lets a reviewer exercise the DOCX requirements without local setup.

**Architecture:** A repository-root multi-stage image compiles the live React bundle into Spring Boot's static resources. The Spring Boot transactional modular monolith serves the SPA, REST authentication, GraphQL, webhooks, and health endpoints from one Render HTTPS origin. A Render-only datasource adapter converts the provider's PostgreSQL connection URI into a Hikari JDBC configuration. A profile-gated bootstrap orchestrator seeds each reviewer organization in its own transaction through existing domain commands under an explicit Hibernate tenant context.

**Tech Stack:** Java 21, Spring Boot 4.1, Spring GraphQL, Spring Security, Hibernate/JPA, HikariCP, PostgreSQL 17, Flyway, Maven, Lombok, Testcontainers, React 19, TypeScript, Apollo Client, Vite, Docker, Render Blueprint, GitHub Actions.

## Global Constraints

- Render region is `oregon` for both the web service and PostgreSQL.
- The deployed browser and API are same-origin; refresh cookies remain `HttpOnly`, `Secure`, and `SameSite=Strict`.
- The repository contains no RSA private key, webhook encryption key, database password, or generated live secret.
- The documented reviewer password is intentionally public demonstration data, but Render receives it through a `sync: false` environment variable and PostgreSQL stores only its Argon2id hash.
- The bootstrap is disabled unless `freightpay.bootstrap.enabled=true` and requires a non-blank runtime password.
- Each organization seeds atomically in a separate transaction and is idempotent on its stable tenant public key.
- Tenant-owned data is created only while `TenantContext` is active and through existing domain commands; application repositories remain derived-query or JPQL based with no native SQL.
- All new identifiers come from the existing `IdGenerator<Long>` Snowflake implementation; no UUID is introduced.
- Backend code keeps the Zeus-style `domain/...` and `infra/...` separation, Lombok data annotations, and `@RequiredArgsConstructor` injection.
- Helpers are introduced only for a provider boundary or a financial/security invariant; trivial pass-through methods are inlined.
- No backward-compatibility layer is required for the old `freightpay.demo.seed-enabled` property.
- Each implementation step begins with a failing focused test, adds the smallest production change, then reruns focused and regression checks.

---

### Task 1: Make the Render runtime configuration explicit and fail-fast

**Files:**
- Create: `backend/src/main/java/com/freightpay/bootstrap/infra/render/RenderDatabaseConnection.java`
- Create: `backend/src/main/java/com/freightpay/bootstrap/infra/render/RenderDataSourceConfiguration.java`
- Create: `backend/src/test/java/com/freightpay/bootstrap/infra/render/RenderDatabaseConnectionTest.java`
- Create: `backend/src/test/java/com/freightpay/bootstrap/infra/render/RenderDataSourceConfigurationTest.java`
- Modify: `backend/src/main/java/com/freightpay/webhook/infra/security/WebhookSecretCipher.java`
- Create: `backend/src/test/java/com/freightpay/webhook/infra/security/WebhookSecretCipherTest.java`
- Create: `backend/src/main/resources/application-render.yml`
- Modify: `backend/src/main/resources/application-local.yml`
- Modify: `backend/src/test/resources/application-test.yml`

**Interfaces:**
- `RenderDatabaseConnection.parse(String)` validates Render's URI and returns decoded `jdbcUrl`, `username`, and `password` values without logging credentials.
- `RenderDataSourceConfiguration.renderDataSource(String)` creates the single `HikariDataSource` used under the `render` profile.
- `WebhookSecretCipher` validates and decodes the 32-byte Base64 master key during bean construction so readiness can never become healthy with an unusable encryption key.

- [ ] **Step 1: Write the provider URI and secret validation tests**

```java
@Test
void parsesRenderConnectionUriAndPercentEncodedCredentials() {
  RenderDatabaseConnection connection =
      RenderDatabaseConnection.parse(
          "postgresql://freight%2Bpay:p%40ss%3Aword@dpg.example.internal:5433/freightpay?sslmode=require");

  assertThat(connection.getJdbcUrl())
      .isEqualTo("jdbc:postgresql://dpg.example.internal:5433/freightpay?sslmode=require");
  assertThat(connection.getUsername()).isEqualTo("freight+pay");
  assertThat(connection.getPassword()).isEqualTo("p@ss:word");
}

@Test
void rejectsAUriWithoutCredentials() {
  assertThatThrownBy(
          () -> RenderDatabaseConnection.parse("postgresql://db.internal/freightpay"))
      .isInstanceOf(IllegalStateException.class)
      .hasMessage("DATABASE_URL must include a username and password");
}

@Test
void rejectsMalformedWebhookMasterKeyAtConstruction() {
  assertThatThrownBy(() -> new WebhookSecretCipher("not-base64"))
      .isInstanceOf(IllegalStateException.class)
      .hasMessage("Webhook master key must be Base64 encoded");
}
```

- [ ] **Step 2: Prove the tests fail before implementation**

Run:

```bash
cd backend
./mvnw -Dtest=RenderDatabaseConnectionTest,RenderDataSourceConfigurationTest,WebhookSecretCipherTest test
```

Expected: FAIL because the Render configuration types do not exist and `WebhookSecretCipher` defers validation.

- [ ] **Step 3: Implement the URI value object and Render datasource**

```java
package com.freightpay.bootstrap.infra.render;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import lombok.Builder;
import lombok.Data;
import org.springframework.web.util.UriUtils;

@Data
@Builder
public class RenderDatabaseConnection {
  private String jdbcUrl;
  private String username;
  private String password;

  public static RenderDatabaseConnection parse(String value) {
    if (value == null || value.isBlank()) {
      throw new IllegalStateException("DATABASE_URL is required");
    }
    URI uri;
    try {
      uri = URI.create(value);
    } catch (IllegalArgumentException exception) {
      throw new IllegalStateException("DATABASE_URL is invalid", exception);
    }
    if (!("postgresql".equals(uri.getScheme()) || "postgres".equals(uri.getScheme()))) {
      throw new IllegalStateException("DATABASE_URL must use the postgresql scheme");
    }
    if (uri.getHost() == null || uri.getRawPath() == null || uri.getRawPath().length() < 2) {
      throw new IllegalStateException("DATABASE_URL must include a host and database");
    }
    String userInfo = uri.getRawUserInfo();
    int separator = userInfo == null ? -1 : userInfo.indexOf(':');
    if (separator < 1 || separator == userInfo.length() - 1) {
      throw new IllegalStateException("DATABASE_URL must include a username and password");
    }
    String host = uri.getHost().contains(":") ? "[" + uri.getHost() + "]" : uri.getHost();
    String query = uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery();
    return RenderDatabaseConnection.builder()
        .jdbcUrl(
            "jdbc:postgresql://"
                + host
                + ":"
                + (uri.getPort() < 0 ? 5432 : uri.getPort())
                + uri.getRawPath()
                + query)
        .username(UriUtils.decode(userInfo.substring(0, separator), StandardCharsets.UTF_8))
        .password(UriUtils.decode(userInfo.substring(separator + 1), StandardCharsets.UTF_8))
        .build();
  }
}
```

```java
@Configuration(proxyBeanMethods = false)
@Profile("render")
public class RenderDataSourceConfiguration {

  @Bean
  DataSource renderDataSource(@Value("${DATABASE_URL}") String databaseUrl) {
    RenderDatabaseConnection connection = RenderDatabaseConnection.parse(databaseUrl);
    HikariConfig config = new HikariConfig();
    config.setJdbcUrl(connection.getJdbcUrl());
    config.setUsername(connection.getUsername());
    config.setPassword(connection.getPassword());
    config.setMaximumPoolSize(5);
    config.setMinimumIdle(1);
    config.setPoolName("freightpay-render");
    return new HikariDataSource(config);
  }
}
```

Change `WebhookSecretCipher` to keep a decoded `byte[] masterKey` final field, validate it in the constructor, and use that field directly in AES-GCM initialization. Remove the old lazy `masterKey()` method.

- [ ] **Step 4: Add profile configuration**

`application-render.yml` must contain:

```yaml
server:
  port: ${PORT:10000}
  forward-headers-strategy: framework

freightpay:
  security:
    allowed-origin: ${FREIGHTPAY_ALLOWED_ORIGIN:${RENDER_EXTERNAL_URL}}
  bootstrap:
    enabled: ${FREIGHTPAY_BOOTSTRAP_ENABLED:false}
    password: ${FREIGHTPAY_BOOTSTRAP_PASSWORD:}
```

`application-local.yml` and `application-test.yml` receive a valid development-only Base64 key. The local profile also replaces `freightpay.demo.seed-enabled` with:

```yaml
freightpay:
  bootstrap:
    enabled: ${FREIGHTPAY_BOOTSTRAP_ENABLED:true}
    password: ${FREIGHTPAY_BOOTSTRAP_PASSWORD:FreightPay!2026}
  security:
    webhook:
      master-key: ${FREIGHTPAY_WEBHOOK_MASTER_KEY:AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=}
```

- [ ] **Step 5: Run focused and application-context checks**

Run:

```bash
cd backend
./mvnw -Dtest=RenderDatabaseConnectionTest,RenderDataSourceConfigurationTest,WebhookSecretCipherTest,FreightPayApplicationTest test
```

Expected: PASS. The datasource test starts PostgreSQL through the existing Testcontainers base, builds a Render-style URI for that container, opens one JDBC connection, and asserts URL, credentials, pool size `5`, minimum idle `1`, and pool name.

- [ ] **Step 6: Commit the runtime boundary**

```bash
git add backend/src/main/java/com/freightpay/bootstrap/infra/render \
  backend/src/test/java/com/freightpay/bootstrap/infra/render \
  backend/src/main/java/com/freightpay/webhook/infra/security/WebhookSecretCipher.java \
  backend/src/test/java/com/freightpay/webhook/infra/security/WebhookSecretCipherTest.java \
  backend/src/main/resources/application-render.yml \
  backend/src/main/resources/application-local.yml \
  backend/src/test/resources/application-test.yml
git commit -m "feat: add fail-fast Render runtime configuration"
```

---

### Task 2: Replace the one-user local seed with an atomic two-tenant reviewer bootstrap

**Files:**
- Delete: `backend/src/main/java/com/freightpay/bootstrap/infra/local/LocalDemoDataInitializer.java`
- Create: `backend/src/main/java/com/freightpay/bootstrap/domain/command/SeedReviewerEnvironmentCommand.java`
- Create: `backend/src/main/java/com/freightpay/bootstrap/domain/command/SeedReviewerOrganizationCommand.java`
- Create: `backend/src/main/java/com/freightpay/bootstrap/infra/ReviewerBootstrapProperties.java`
- Create: `backend/src/main/java/com/freightpay/bootstrap/infra/ReviewerDataInitializer.java`
- Create: `backend/src/test/java/com/freightpay/bootstrap/domain/command/ReviewerEnvironmentSeedIntegrationTest.java`
- Create: `backend/src/test/java/com/freightpay/bootstrap/domain/command/ReviewerOrganizationRollbackIntegrationTest.java`
- Modify: `backend/src/main/resources/application-local.yml`

**Interfaces:**
- `ReviewerDataInitializer` runs only for `local` or `render` and only when `freightpay.bootstrap.enabled=true`.
- `SeedReviewerEnvironmentCommand.execute(String password)` owns the immutable Northstar and Maple definitions and invokes each organization through `CommandExecutor.executeWithinTenant`.
- `SeedReviewerOrganizationCommand.execute(SeedReviewerOrganizationCommandData)` is the public, proxied `@Transactional` boundary for exactly one organization.

- [ ] **Step 1: Write integration tests against an empty Testcontainers database**

```java
@Test
void seedsTwoOrganizationsAndSixDistinctRoleUsers() {
  seedReviewerEnvironmentCommand.execute("FreightPay!2026");

  Tenant northstar = tenantRepository.findByPublicKeyAndActiveTrue("northstar-logistics").orElseThrow();
  Tenant maple = tenantRepository.findByPublicKeyAndActiveTrue("maple-freight-systems").orElseThrow();
  assertThat(appUserRepository.count()).isEqualTo(6);

  assertMemberships(northstar.getId(), Role.AP_ADMIN, Role.AP_OPERATOR, Role.AUDITOR);
  assertMemberships(maple.getId(), Role.AP_ADMIN, Role.AP_OPERATOR, Role.AUDITOR);
  assertThat(northstar.getId()).isNotEqualTo(maple.getId());
}

@Test
void aSecondExecutionDoesNotDuplicateIdentityOrFinancialHistory() {
  seedReviewerEnvironmentCommand.execute("FreightPay!2026");
  SeedCounts first = captureCounts();

  seedReviewerEnvironmentCommand.execute("FreightPay!2026");

  assertThat(captureCounts()).isEqualTo(first);
}

@ParameterizedTest
@ValueSource(strings = {
  "admin@northstar.test", "operator@northstar.test", "auditor@northstar.test",
  "admin@maplefreight.test", "operator@maplefreight.test", "auditor@maplefreight.test"
})
void everyDocumentedCredentialCanLogIn(String email) {
  LoginResult result = loginCommand.execute(LoginCommandData.builder()
      .email(email)
      .password("FreightPay!2026")
      .build());

  assertThat(result.getMemberships()).hasSize(1);
}
```

The rollback test calls the organization command with rate `0` after identity creation and asserts that its tenant, users, memberships, accounts, vendors, invoices, payments, refunds, journals, and entries are all absent after the expected domain exception.

- [ ] **Step 2: Prove the bootstrap tests fail before the refactor**

Run:

```bash
cd backend
./mvnw -Dtest=ReviewerEnvironmentSeedIntegrationTest,ReviewerOrganizationRollbackIntegrationTest test
```

Expected: FAIL because the command and six-user environment do not exist.

- [ ] **Step 3: Implement validated bootstrap properties and the startup adapter**

```java
@Component
@ConfigurationProperties("freightpay.bootstrap")
@ConditionalOnProperty(name = "freightpay.bootstrap.enabled", havingValue = "true")
@Validated
@Data
public class ReviewerBootstrapProperties {
  private boolean enabled;

  @NotBlank
  private String password;
}
```

```java
@Component
@Profile({"local", "render"})
@ConditionalOnProperty(name = "freightpay.bootstrap.enabled", havingValue = "true")
@RequiredArgsConstructor
public class ReviewerDataInitializer implements ApplicationRunner {
  private final ReviewerBootstrapProperties properties;
  private final SeedReviewerEnvironmentCommand seedReviewerEnvironmentCommand;

  @Override
  public void run(ApplicationArguments arguments) {
    seedReviewerEnvironmentCommand.execute(properties.getPassword());
  }
}
```

- [ ] **Step 4: Implement the transaction ordering and seed identities**

The environment command allocates tenant, administrator-user, and administrator-membership Snowflake IDs before setting context. It must call the proxied organization command only after context is active:

```java
Long tenantId = idGenerator.newId();
Long adminUserId = idGenerator.newId();
Long adminMembershipId = idGenerator.newId();
TenantContext adminContext = TenantContext.builder()
    .tenantId(tenantId)
    .userId(adminUserId)
    .membershipId(adminMembershipId)
    .roles(Set.of(Role.AP_ADMIN.name()))
    .build();

commandExecutor.executeWithinTenant(
    adminContext,
    () -> seedReviewerOrganizationCommand.execute(
        definition.toCommandData(tenantId, adminUserId, adminMembershipId, password)));
```

`SeedReviewerOrganizationCommand.execute` begins with the stable public-key check. When absent, one transaction creates the tenant, three globally distinct `AppUser` rows, three tenant memberships, and all financial records. It uses `PasswordEncoder`, `Clock`, and `IdGenerator<Long>` directly, then delegates financial behavior to the existing account, vendor, exchange-rate, invoice, payment, and refund commands.

The nested command data types use `@Data @Builder` and contain every value needed for deterministic seeding:

```java
@Data
@Builder
public static class SeedReviewerOrganizationCommandData {
  private Long tenantId;
  private Long adminUserId;
  private Long adminMembershipId;
  private String publicKey;
  private String name;
  private String timeZone;
  private String referencePrefix;
  private BigDecimal usdCadRate;
  private String password;
  private List<ReviewerIdentityData> identities;
}

@Data
@Builder
public static class ReviewerIdentityData {
  private Long userId;
  private Long membershipId;
  private String email;
  private String displayName;
  private Role role;
}
```

Use these exact identities:

| Tenant | Display name | Email | Role |
|---|---|---|---|
| Northstar Logistics | Maya Chen | `admin@northstar.test` | `AP_ADMIN` |
| Northstar Logistics | Jordan Bell | `operator@northstar.test` | `AP_OPERATOR` |
| Northstar Logistics | Sofia Reyes | `auditor@northstar.test` | `AUDITOR` |
| Maple Freight Systems | Olivia Martin | `admin@maplefreight.test` | `AP_ADMIN` |
| Maple Freight Systems | Liam Patel | `operator@maplefreight.test` | `AP_OPERATOR` |
| Maple Freight Systems | Chloe Tremblay | `auditor@maplefreight.test` | `AUDITOR` |

Northstar uses `America/Chicago`, rate `1.372500000000`, and the existing `ATL`, `FRONT`, and `GLX` examples. Maple uses `America/Toronto`, rate `1.365000000000`, `MAP`-prefixed invoice/provider references, different invoice amounts, and its own three transportation vendors. Both organizations receive USD/CAD accounts, one overdue USD invoice with a partial payment and partial refund, one fully paid USD invoice, one sent CAD invoice settling in USD, and one draft CAD invoice settling in CAD.

- [ ] **Step 5: Verify atomicity, idempotency, logins, and regression behavior**

Run:

```bash
cd backend
./mvnw -Dtest=ReviewerEnvironmentSeedIntegrationTest,ReviewerOrganizationRollbackIntegrationTest,AuthServiceIntegrationTest,TenantIsolationIntegrationTest test
```

Expected: PASS. The six emails each return exactly one membership, rerunning changes no count, and the forced organization failure leaves no rows.

- [ ] **Step 6: Run architecture checks and commit**

Run:

```bash
cd backend
./mvnw -Dtest=ModuleArchitectureTest test
```

Expected: PASS with bootstrap commands under `domain/command`, startup/configuration adapters under `infra`, and no repository access from GraphQL controllers.

Commit:

```bash
git add backend/src/main/java/com/freightpay/bootstrap \
  backend/src/test/java/com/freightpay/bootstrap \
  backend/src/main/resources/application-local.yml
git commit -m "feat: seed isolated reviewer organizations"
```

---

### Task 3: Serve the live React SPA safely from Spring Boot

**Files:**
- Create: `backend/src/main/java/com/freightpay/bootstrap/infra/web/SpaForwardController.java`
- Create: `backend/src/main/java/com/freightpay/bootstrap/infra/web/StaticResourceConfiguration.java`
- Create: `backend/src/test/java/com/freightpay/bootstrap/infra/web/SpaForwardControllerTest.java`
- Modify: `backend/src/main/java/com/freightpay/identity/infra/security/SecurityConfiguration.java`
- Modify: `backend/src/test/java/com/freightpay/identity/infra/http/AuthControllerTest.java`
- Modify: `frontend/src/lib/apollo.ts`
- Create: `frontend/src/lib/apollo.test.ts`

**Interfaces:**
- Only known client routes forward to `/index.html`; `/graphql`, `/auth`, `/webhooks`, `/actuator`, and missing assets retain their API/static semantics.
- Empty `VITE_API_URL` means same origin, while an undefined value keeps `http://localhost:8080` for direct frontend development.
- Public SPA resources are unauthenticated, while product APIs retain Bearer-token authorization.

- [ ] **Step 1: Write route, security-header, and same-origin tests**

```java
@ParameterizedTest
@ValueSource(strings = {
  "/", "/invoices", "/invoices/123", "/payments", "/refunds", "/ledger",
  "/vendors", "/accounts", "/exchange-rates", "/audit"
})
void knownReactRouteForwardsToIndex(String route) throws Exception {
  mockMvc.perform(get(route)).andExpect(forwardedUrl("/index.html"));
}

@Test
void graphqlIsNotHandledBySpaController() throws Exception {
  mockMvc.perform(get("/graphql")).andExpect(status().isNotFound());
}
```

```ts
it("uses a relative GraphQL URL when the build-time API URL is empty", () => {
  expect(graphqlUri("")).toBe("/graphql");
});

it("keeps the direct-development backend default when the variable is absent", () => {
  expect(graphqlUri(undefined)).toBe("http://localhost:8080/graphql");
});
```

- [ ] **Step 2: Run the focused tests and confirm failure**

Run:

```bash
cd backend
./mvnw -Dtest=SpaForwardControllerTest,AuthControllerTest test
cd ../frontend
npm test -- --run src/lib/apollo.test.ts
```

Expected: FAIL because the SPA mapping, public-resource policy, CSP, and URI seam do not exist.

- [ ] **Step 3: Implement exact SPA mappings and cache policy**

```java
@Controller
public class SpaForwardController {
  @GetMapping({
    "/", "/invoices", "/invoices/{invoiceId:\\d+}", "/payments", "/refunds", "/ledger",
    "/vendors", "/accounts", "/exchange-rates", "/audit"
  })
  public String forward() {
    return "forward:/index.html";
  }
}
```

`StaticResourceConfiguration` uses `WebMvcConfigurer` to apply one-year public immutable caching only to `/assets/**` and `CacheControl.noStore()` to `/index.html`. It does not add a catch-all resource handler.

- [ ] **Step 4: Update HTTP security for the combined origin**

Permit only the static shell resources and known SPA paths in addition to the existing auth/webhook/health exceptions. Keep `/graphql` authenticated. Replace `default-src 'none'` with this explicit CSP, required by the actual CSS font imports and dashboard width style:

```text
default-src 'self'; object-src 'none'; base-uri 'none'; frame-ancestors 'none';
script-src 'self'; style-src 'self' 'unsafe-inline' https://fonts.googleapis.com;
font-src 'self' https://fonts.gstatic.com; img-src 'self' data:;
connect-src 'self'; form-action 'self'
```

The test asserts a signed-out GET `/` is permitted, GraphQL without a token is `401`, frame denial remains present, and the CSP includes `connect-src 'self'`.

- [ ] **Step 5: Make API URL selection directly testable**

```ts
export function graphqlUri(configuredApiUrl: string | undefined) {
  const baseUrl = configuredApiUrl === undefined ? "http://localhost:8080" : configuredApiUrl;
  return `${baseUrl}/graphql`;
}
```

Use the same resolved base for `/auth` exports, without treating the empty string as falsy. This preserves direct Vite development and enables Render same-origin builds.

- [ ] **Step 6: Verify and commit the web boundary**

Run:

```bash
cd backend
./mvnw -Dtest=SpaForwardControllerTest,AuthControllerTest test
cd ../frontend
npm run check
```

Expected: PASS, including eight existing frontend tests plus the new Apollo URL tests and a production build.

Commit:

```bash
git add backend/src/main/java/com/freightpay/bootstrap/infra/web \
  backend/src/test/java/com/freightpay/bootstrap/infra/web \
  backend/src/main/java/com/freightpay/identity/infra/security/SecurityConfiguration.java \
  backend/src/test/java/com/freightpay/identity/infra/http/AuthControllerTest.java \
  frontend/src/lib/apollo.ts frontend/src/lib/apollo.test.ts
git commit -m "feat: serve the live console from Spring Boot"
```

---

### Task 4: Build and smoke-test the combined production image

**Files:**
- Create: `Dockerfile.render`
- Create: `.dockerignore`
- Create: `compose.render.yml`
- Create: `scripts/render-smoke.sh`
- Modify: `Makefile`

**Interfaces:**
- `Dockerfile.render` produces one non-root Java 21 image containing the Vite live bundle and Spring Boot application.
- `compose.render.yml` runs that exact image under the `render` profile against PostgreSQL 17.
- `scripts/render-smoke.sh` generates ephemeral RSA/AES secrets outside the repository, starts the stack, and proves readiness, SPA deep links, GraphQL protection, login, and tenant identity.

- [ ] **Step 1: Add a smoke script that initially fails because no combined image exists**

The script must use `set -euo pipefail`, a `mktemp -d` secret directory, and an `EXIT` trap that runs `docker compose -f compose.render.yml down -v` and deletes only that temporary directory. It generates a 3072-bit PKCS#8 private key, derives the public key, and generates 32 random webhook bytes:

```bash
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:3072 -out "$secret_dir/private.pem"
openssl pkey -in "$secret_dir/private.pem" -pubout -out "$secret_dir/public.pem"
export FREIGHTPAY_JWT_PRIVATE_KEY="$(<"$secret_dir/private.pem")"
export FREIGHTPAY_JWT_PUBLIC_KEY="$(<"$secret_dir/public.pem")"
export FREIGHTPAY_WEBHOOK_MASTER_KEY="$(openssl rand -base64 32)"
export FREIGHTPAY_BOOTSTRAP_PASSWORD='FreightPay!2026'
docker compose -f compose.render.yml up --build --wait
```

Then assert:

```bash
curl --fail --silent http://localhost:10000/actuator/health/readiness | jq -e '.status == "UP"'
curl --fail --silent http://localhost:10000/invoices/123 | rg -q '<div id="root"></div>'
test "$(curl --silent --output /dev/null --write-out '%{http_code}' http://localhost:10000/graphql)" = "401"
curl --fail --silent \
  -H 'Content-Type: application/json' \
  -H 'Origin: http://localhost:10000' \
  --data '{"email":"admin@northstar.test","password":"FreightPay!2026"}' \
  http://localhost:10000/auth/login | jq -e '.memberships[0].tenantName == "Northstar Logistics"'
```

Run: `./scripts/render-smoke.sh`

Expected: FAIL because `Dockerfile.render` and `compose.render.yml` do not exist.

- [ ] **Step 2: Add the multi-stage image**

The frontend stage uses Node 24 Alpine, copies `frontend/package*.json`, installs with `npm ci`, copies the backend GraphQL SDL needed by `frontend/codegen.ts`, copies the frontend source, and builds with:

```dockerfile
ARG VITE_API_URL=""
ENV VITE_API_URL=${VITE_API_URL}
ENV VITE_DEMO_MODE=false
ENV VITE_PREFILL_DEMO_LOGIN=false
RUN npm run graphql:codegen && npm run build
```

The backend stage uses Temurin Java 21 JDK Alpine, primes Maven dependencies from `backend/.mvn`, `backend/mvnw`, and `backend/pom.xml`, copies backend source, then copies frontend output to `src/main/resources/static` before `./mvnw --batch-mode -DskipTests package`.

The runtime stage uses Temurin Java 21 JRE Alpine, creates the `freightpay` group/user, owns `/app`, copies only the JAR, declares port `10000`, switches to the non-root user, and runs:

```dockerfile
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-Djava.security.egd=file:/dev/urandom", "-jar", "/app/app.jar"]
```

- [ ] **Step 3: Add the Render-profile smoke composition**

`compose.render.yml` defines PostgreSQL 17 and the combined app with:

```yaml
environment:
  SPRING_PROFILES_ACTIVE: render
  DATABASE_URL: postgresql://freightpay:freightpay@postgres:5432/freightpay
  RENDER_EXTERNAL_URL: http://localhost:10000
  FREIGHTPAY_JWT_PRIVATE_KEY: ${FREIGHTPAY_JWT_PRIVATE_KEY:?required}
  FREIGHTPAY_JWT_PUBLIC_KEY: ${FREIGHTPAY_JWT_PUBLIC_KEY:?required}
  FREIGHTPAY_WEBHOOK_MASTER_KEY: ${FREIGHTPAY_WEBHOOK_MASTER_KEY:?required}
  FREIGHTPAY_BOOTSTRAP_ENABLED: "true"
  FREIGHTPAY_BOOTSTRAP_PASSWORD: ${FREIGHTPAY_BOOTSTRAP_PASSWORD:?required}
```

The database has a `pg_isready` health check; the app depends on database health and has a readiness health check. No secret value is present in the file.

- [ ] **Step 4: Build and run the exact production artifact**

Run:

```bash
chmod +x scripts/render-smoke.sh
./scripts/render-smoke.sh
```

Expected: PASS. The image is non-root, readiness is `UP`, a deep link returns the React shell, unauthenticated GraphQL returns `401`, and the real Northstar login returns one membership.

- [ ] **Step 5: Add repeatable commands and commit**

Add `render-build` and `render-smoke` phony targets to `Makefile`:

```make
render-build:
	docker build -f Dockerfile.render -t freightpay-render .

render-smoke:
	./scripts/render-smoke.sh
```

Commit:

```bash
git add Dockerfile.render .dockerignore compose.render.yml scripts/render-smoke.sh Makefile
git commit -m "build: package the combined Render service"
```

---

### Task 5: Define the Oregon Render Blueprint and CI release gate

**Files:**
- Create: `render.yaml`
- Modify: `.github/workflows/ci.yml`
- Create: `scripts/scan-tracked-secrets.sh`

**Interfaces:**
- Render creates `freightpay` and `freightpay-db` in Oregon.
- Automatic deployment waits for GitHub checks to pass.
- CI builds and smoke-tests the exact combined image and rejects tracked PEM/private-key material.

- [ ] **Step 1: Add blueprint assertions before the blueprint exists**

Add a CI shell step that parses the checked-in YAML using Ruby's standard YAML parser and asserts:

```ruby
blueprint = YAML.safe_load_file("render.yaml")
abort unless blueprint.fetch("services").size == 1
abort unless blueprint.fetch("databases").size == 1
service = blueprint.fetch("services").fetch(0)
database = blueprint.fetch("databases").fetch(0)
abort unless service.values_at("type", "runtime", "plan", "region") == ["web", "docker", "free", "oregon"]
abort unless service["healthCheckPath"] == "/actuator/health/readiness"
abort unless service["autoDeployTrigger"] == "checksPass"
abort unless database.values_at("plan", "region", "postgresMajorVersion") == ["free", "oregon", "17"]
```

Run: `ruby -e '<the assertions above>'`

Expected: FAIL because `render.yaml` does not exist.

- [ ] **Step 2: Add the exact Render Blueprint**

```yaml
services:
  - type: web
    name: freightpay
    runtime: docker
    plan: free
    region: oregon
    dockerfilePath: ./Dockerfile.render
    dockerContext: .
    healthCheckPath: /actuator/health/readiness
    autoDeployTrigger: checksPass
    maxShutdownDelaySeconds: 30
    envVars:
      - key: SPRING_PROFILES_ACTIVE
        value: render
      - key: DATABASE_URL
        fromDatabase:
          name: freightpay-db
          property: connectionString
      - key: FREIGHTPAY_WEBHOOK_MASTER_KEY
        sync: false
      - key: FREIGHTPAY_JWT_PRIVATE_KEY
        sync: false
      - key: FREIGHTPAY_JWT_PUBLIC_KEY
        sync: false
      - key: FREIGHTPAY_BOOTSTRAP_ENABLED
        value: "true"
      - key: FREIGHTPAY_BOOTSTRAP_PASSWORD
        sync: false

databases:
  - name: freightpay-db
    plan: free
    region: oregon
    databaseName: freightpay
    user: freightpay
    postgresMajorVersion: "17"
    ipAllowList: []
```

- [ ] **Step 3: Add a narrow tracked-secret scanner**

`scripts/scan-tracked-secrets.sh` inspects only `git ls-files` and fails on PEM private-key headers or assignments containing the names `FREIGHTPAY_JWT_PRIVATE_KEY`, `FREIGHTPAY_WEBHOOK_MASTER_KEY`, and `DATABASE_URL` followed by a literal non-placeholder secret. It explicitly permits variable references, Blueprint `sync: false`, tests using synthetic values, and documentation naming the variables. The Blueprint validator requires every format-sensitive secret to use `sync: false`; generic generated values cannot guarantee the webhook cipher's exact Base64-decoded length.

Run: `./scripts/scan-tracked-secrets.sh`

Expected: PASS without printing candidate secret contents.

- [ ] **Step 4: Extend CI**

After backend and frontend jobs pass, the container job must:

1. validate `compose.yml` and `compose.render.yml`;
2. validate the Blueprint assertions;
3. run `scripts/scan-tracked-secrets.sh`;
4. build `Dockerfile.render`; and
5. run `scripts/render-smoke.sh`.

The smoke script owns cleanup even when a check fails. Keep the existing backend/frontend image builds so local Compose remains covered.

- [ ] **Step 5: Verify and commit infrastructure**

Run:

```bash
ruby -e 'require "yaml"; blueprint = YAML.safe_load_file("render.yaml"); abort unless blueprint.fetch("services").size == 1 && blueprint.fetch("services").fetch(0)["region"] == "oregon"; abort unless blueprint.fetch("databases").size == 1 && blueprint.fetch("databases").fetch(0)["region"] == "oregon"'
./scripts/scan-tracked-secrets.sh
./scripts/render-smoke.sh
```

Expected: PASS with both resources fixed to Oregon and no tracked secrets.

Commit:

```bash
git add render.yaml .github/workflows/ci.yml scripts/scan-tracked-secrets.sh
git commit -m "ci: gate the Oregon Render deployment"
```

---

### Task 6: Document the live reviewer workflow before provisioning

**Files:**
- Modify: `README.md`
- Modify: `docs/superpowers/specs/2026-07-10-render-live-deployment-design.md`

- [ ] **Step 1: Update README deployment modes and credentials**

The first screen distinguishes:

- live Render application as the real backend/database environment, without publishing a guessed URL before provisioning succeeds;
- static GitHub Pages representative-data mode; and
- local Docker Compose real stack.

Document all six users in a table with tenant, role, email, and the shared password `FreightPay!2026`. State that there is no self-registration. Include the free-tier cold-start delay, PostgreSQL 30-day expiration, 1 GB limit, and no-backup warning next to the live link.

Add the exact focused DOCX verification command:

```bash
cd backend
./mvnw -Dtest=LedgerPostingServiceIntegrationTest,InvoiceLifecycleIntegrationTest,PaymentServiceIntegrationTest,PaymentConcurrencyIntegrationTest,RefundServiceIntegrationTest,RefundConcurrencyIntegrationTest,FxServiceTest test
```

Add the full local gates:

```bash
make verify
make render-smoke
```

- [ ] **Step 2: Verify documentation has no stale one-user or static-only claims**

Run:

```bash
rg -n "admin@northstar|operator@northstar|auditor@northstar|admin@maplefreight|operator@maplefreight|auditor@maplefreight|Render|Oregon|cold start|30 days|no backups" README.md
if rg -n "Deploy the Spring Boot service|only admin@northstar|hosted link runs an interactive representative-data mode" README.md; then exit 1; fi
```

Expected: all six users and limitations are present; stale future-work/static-only wording is absent.

- [ ] **Step 3: Commit documentation**

```bash
git add README.md docs/superpowers/specs/2026-07-10-render-live-deployment-design.md
git commit -m "docs: add the live reviewer runbook"
```

---

### Task 7: Run the complete release verification and publish GitHub

**Files:**
- No new files expected.

- [ ] **Step 1: Format and run the full backend suite**

Run:

```bash
cd backend
./mvnw spotless:apply
./mvnw --batch-mode verify
```

Expected: PASS with all unit, Testcontainers, jqwik, architecture, migration, concurrency, and bootstrap tests; Spotless leaves no diff outside intended formatting.

- [ ] **Step 2: Run the full frontend and production-image gates**

Run:

```bash
cd ../frontend
npm run check
cd ..
./scripts/scan-tracked-secrets.sh
./scripts/render-smoke.sh
git status --short
```

Expected: frontend checks pass, tracked-secret scan passes, production smoke passes, and status contains only deliberate changes. Commit any formatter-only diff with `style: format Render deployment code`.

- [ ] **Step 3: Review the full diff and repository identity**

Run:

```bash
git diff --check
git config --local user.name
git config --local user.email
git log --oneline --decorate -8
```

Expected: no whitespace errors, local identity `tan2000-max` / `taneshat2000@gmail.com`, and scoped commits matching Tasks 1-6.

- [ ] **Step 4: Push and wait for GitHub gates**

Run:

```bash
git push origin main
gh run list --branch main --limit 5
```

Expected: CI and Pages workflows complete successfully for the pushed commit before Render deployment begins.

---

### Task 8: Provision Render in Oregon and validate the live system

**External state:** Render dashboard/Blueprint, generated Render HTTPS URL, Render PostgreSQL.

- [ ] **Step 1: Generate deployment-only RSA material outside the repository**

Run from `/Users/mradulsingh/freightpay`:

```bash
secret_dir="$(mktemp -d /private/tmp/freightpay-render.XXXXXX)"
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:3072 -out "$secret_dir/private.pem"
openssl pkey -in "$secret_dir/private.pem" -pubout -out "$secret_dir/public.pem"
chmod 600 "$secret_dir/private.pem" "$secret_dir/public.pem"
```

Do not print either key in terminal output. Use the files as the values for Render's `FREIGHTPAY_JWT_PRIVATE_KEY` and `FREIGHTPAY_JWT_PUBLIC_KEY` prompts. Set `FREIGHTPAY_BOOTSTRAP_PASSWORD` to `FreightPay!2026`. Render generates the webhook key and database credentials.

- [ ] **Step 2: Create the Blueprint resources**

In Render, create a Blueprint from `tan2000-max/freightpay`, confirm the Blueprint path `render.yaml`, verify both `freightpay` and `freightpay-db` display Oregon before applying, enter the three `sync: false` values, and start creation.

Expected: PostgreSQL becomes available, the Docker build completes, Flyway validates, the two tenant transactions commit, and `/actuator/health/readiness` becomes `UP` at Render's generated HTTPS URL.

- [ ] **Step 3: Verify authentication, roles, and tenant isolation from a clean browser**

For every documented email:

1. log in with `FreightPay!2026`;
2. assert exactly one tenant and the expected role;
3. confirm the header shows Northstar or Maple as expected;
4. log out before testing the next identity.

As Northstar admin, create and send an invoice, apply a partial payment, create a partial refund, and inspect the balanced journal. As Northstar operator, exercise an allowed invoice/payment action and verify an administrator-only action is denied. As Northstar auditor, verify reads work and a mutation is denied. Log in to Maple and prove the Northstar vendor, invoice number, payment reference, and journal are absent.

- [ ] **Step 4: Verify browser/runtime details**

From a clean browser session:

- open `/invoices` directly and confirm the React shell loads;
- refresh an authenticated page and confirm refresh-token recovery;
- confirm GraphQL without a Bearer token is `401`;
- confirm cookies are `Secure` and `SameSite=Strict`;
- confirm static hashed assets use immutable caching while HTML does not;
- allow one cold start and record the reviewer-visible wake-up behavior;
- inspect Render logs for secrets, stack traces, tenant leakage, and migration warnings.

- [ ] **Step 5: Insert the verified README URL and close the loop**

Insert the exact generated Render HTTPS URL. Then run:

```bash
git diff --check
git add README.md
git commit -m "docs: publish the live FreightPay URL"
git push origin main
gh run list --branch main --limit 5
```

Wait for GitHub CI and the Render `checksPass` deployment to become healthy, repeat readiness and login smoke checks, and confirm the README link opens the final deployment.

Delete only the temporary key directory after Render has securely stored the values:

```bash
rm -rf "$secret_dir"
```

Expected final state: the public GitHub repository, static Pages demonstration, and live Oregon Render environment are all accessible; the live environment runs the real backend/database with six documented users; all automated and live acceptance checks pass; no secret is committed.

---

## Plan Self-Review

- The plan covers every approved design section: provider adapter, Oregon topology, same-origin packaging, secrets, six users, two atomic tenant seeds, role/isolation verification, free-tier documentation, CI, provisioning, and final live URL.
- The test order proves failures before production changes and includes exact focused and full-suite commands.
- New Java types use `Long`, Lombok annotations, constructor injection, module packages, JPA repositories, and existing domain commands consistently.
- No implementation placeholder, alternate secret source, native repository query, cross-origin cookie relaxation, or backward-compatibility branch remains.
- Provisioning is deliberately last so Render only receives a commit that passed local and GitHub release gates.
