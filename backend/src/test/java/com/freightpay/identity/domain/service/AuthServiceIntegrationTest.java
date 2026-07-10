package com.freightpay.identity.domain.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.freightpay.identity.domain.command.LoginCommand.LoginCommandData;
import com.freightpay.identity.domain.command.SelectTenantCommand.SelectTenantCommandData;
import com.freightpay.identity.domain.dto.LoginResult;
import com.freightpay.identity.domain.dto.SessionTokens;
import com.freightpay.identity.domain.exception.AuthenticationFailedException;
import com.freightpay.identity.domain.exception.ForbiddenException;
import com.freightpay.identity.domain.exception.RefreshTokenReuseException;
import com.freightpay.identity.domain.exception.RevokedSessionException;
import com.freightpay.support.PostgresIntegrationTest;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

class AuthServiceIntegrationTest extends PostgresIntegrationTest {

  private static final UUID TENANT_A = UUID.fromString("10000000-0000-0000-0000-000000000001");
  private static final UUID TENANT_B = UUID.fromString("20000000-0000-0000-0000-000000000002");
  private static final UUID USER_ID = UUID.fromString("30000000-0000-0000-0000-000000000003");
  private static final UUID OTHER_USER_ID = UUID.fromString("40000000-0000-0000-0000-000000000004");
  private static final UUID MEMBERSHIP_A = UUID.fromString("50000000-0000-0000-0000-000000000005");
  private static final UUID MEMBERSHIP_B = UUID.fromString("60000000-0000-0000-0000-000000000006");

  @Autowired private AuthService authService;
  @Autowired private JdbcClient jdbcClient;
  @Autowired private JwtDecoder jwtDecoder;
  @Autowired private PasswordEncoder passwordEncoder;

  @BeforeEach
  void seedIdentity() {
    jdbcClient.sql("delete from audit_schema.audit_event").update();
    jdbcClient.sql("delete from identity_schema.refresh_session").update();
    jdbcClient.sql("delete from identity_schema.tenant_membership").update();
    jdbcClient.sql("delete from identity_schema.app_user").update();
    jdbcClient.sql("delete from identity_schema.tenant").update();

    insertTenant(TENANT_A, "northstar", "Northstar Logistics", true);
    insertTenant(TENANT_B, "mapleline", "MapleLine Freight", true);
    insertUser(USER_ID, "admin@northstar.test", "FreightPay!2026", true);
    insertUser(OTHER_USER_ID, "operator@mapleline.test", "FreightPay!2026", true);
    insertMembership(MEMBERSHIP_A, TENANT_A, USER_ID, "AP_ADMIN", true);
    insertMembership(MEMBERSHIP_B, TENANT_B, OTHER_USER_ID, "AP_OPERATOR", true);
  }

  @Test
  void loginNormalizesEmailAndReturnsOnlyActiveOwnedMemberships() {
    LoginResult result =
        authService.login(loginData("  ADMIN@NorthStar.Test  ", "FreightPay!2026"));

    assertThat(result.getDisplayName()).isEqualTo("FreightPay Admin");
    assertThat(result.getTenantSelectionToken()).isNotBlank();
    assertThat(result.getMemberships())
        .singleElement()
        .satisfies(
            membership -> {
              assertThat(membership.getMembershipId()).isEqualTo(MEMBERSHIP_A);
              assertThat(membership.getTenantPublicKey()).isEqualTo("northstar");
              assertThat(membership.getRole()).isEqualTo("AP_ADMIN");
            });
  }

  @Test
  void invalidEmailAndWrongPasswordShareOneGenericFailure() {
    assertThatThrownBy(
            () -> authService.login(loginData("missing@example.test", "irrelevant-password")))
        .isInstanceOf(AuthenticationFailedException.class)
        .hasMessage("Invalid email or password");

    assertThatThrownBy(() -> authService.login(loginData("admin@northstar.test", "wrong-password")))
        .isInstanceOf(AuthenticationFailedException.class)
        .hasMessage("Invalid email or password");
  }

  @Test
  void jwtCannotSelectAnUnownedMembership() {
    LoginResult login = authService.login(loginData("admin@northstar.test", "FreightPay!2026"));

    assertThatThrownBy(
            () ->
                authService.selectTenant(
                    SelectTenantCommandData.builder()
                        .tenantSelectionToken(login.getTenantSelectionToken())
                        .membershipId(MEMBERSHIP_B)
                        .build()))
        .isInstanceOf(ForbiddenException.class);
  }

  @Test
  void tenantSelectionIssuesPinnedFifteenMinuteMembershipJwt() {
    SessionTokens tokens = selectTenant();
    Jwt jwt = jwtDecoder.decode(tokens.getAccessToken());

    assertThat(jwt.getHeaders()).containsEntry("alg", "RS256");
    assertThat(jwt.getSubject()).isEqualTo(USER_ID.toString());
    assertThat(jwt.getClaimAsString("membership_id")).isEqualTo(MEMBERSHIP_A.toString());
    assertThat(jwt.getClaimAsString("tenant_id")).isEqualTo(TENANT_A.toString());
    assertThat(jwt.getClaimAsString("role")).isEqualTo("AP_ADMIN");
    assertThat(jwt.getClaimAsString("sid")).isNotBlank();
    assertThat(jwt.getId()).isNotBlank();
    assertThat(jwt.getAudience()).containsExactly("freightpay-api");
    assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt()))
        .isEqualTo(Duration.ofMinutes(15));
    assertThat(tokens.getRefreshToken()).isNotBlank();
    assertThat(tokens.getCsrfToken()).isNotBlank();
  }

  @Test
  void refreshRotationRevokesFamilyOnReuse() {
    SessionTokens first = selectTenant();
    SessionTokens second = authService.refresh(first.getRefreshToken());

    assertThat(second.getRefreshToken()).isNotEqualTo(first.getRefreshToken());
    assertThatThrownBy(() -> authService.refresh(first.getRefreshToken()))
        .isInstanceOf(RefreshTokenReuseException.class);
    assertThatThrownBy(() -> authService.refresh(second.getRefreshToken()))
        .isInstanceOf(RevokedSessionException.class);
  }

  @Test
  void disabledMembershipCannotRefresh() {
    SessionTokens tokens = selectTenant();
    jdbcClient
        .sql("update identity_schema.tenant_membership set active = false where id = :id")
        .param("id", MEMBERSHIP_A)
        .update();

    assertThatThrownBy(() -> authService.refresh(tokens.getRefreshToken()))
        .isInstanceOf(RevokedSessionException.class);
  }

  @Test
  void disabledUserCannotSelectTenantOrRefreshAnExistingSession() {
    LoginResult login = authService.login(loginData("admin@northstar.test", "FreightPay!2026"));
    SessionTokens tokens =
        authService.selectTenant(
            SelectTenantCommandData.builder()
                .tenantSelectionToken(login.getTenantSelectionToken())
                .membershipId(MEMBERSHIP_A)
                .build());
    jdbcClient
        .sql("update identity_schema.app_user set active = false where id = :id")
        .param("id", USER_ID)
        .update();

    assertThatThrownBy(
            () ->
                authService.selectTenant(
                    SelectTenantCommandData.builder()
                        .tenantSelectionToken(login.getTenantSelectionToken())
                        .membershipId(MEMBERSHIP_A)
                        .build()))
        .isInstanceOf(ForbiddenException.class);
    assertThatThrownBy(() -> authService.refresh(tokens.getRefreshToken()))
        .isInstanceOf(RevokedSessionException.class);
  }

  @Test
  void logoutRevokesTheRefreshSession() {
    SessionTokens tokens = selectTenant();

    authService.logout(tokens.getRefreshToken());

    assertThatThrownBy(() -> authService.refresh(tokens.getRefreshToken()))
        .isInstanceOf(RevokedSessionException.class);
  }

  private SessionTokens selectTenant() {
    LoginResult login = authService.login(loginData("admin@northstar.test", "FreightPay!2026"));
    return authService.selectTenant(
        SelectTenantCommandData.builder()
            .tenantSelectionToken(login.getTenantSelectionToken())
            .membershipId(MEMBERSHIP_A)
            .build());
  }

  private LoginCommandData loginData(String email, String password) {
    return LoginCommandData.builder().email(email).password(password).build();
  }

  private void insertTenant(UUID id, String publicKey, String name, boolean active) {
    jdbcClient
        .sql(
            """
            insert into identity_schema.tenant (
                id, public_key, name, base_currency, time_zone, active, created_at, updated_at
            ) values (
                :id, :publicKey, :name, 'USD', 'America/Chicago', :active, now(), now()
            )
            """)
        .param("id", id)
        .param("publicKey", publicKey)
        .param("name", name)
        .param("active", active)
        .update();
  }

  private void insertUser(UUID id, String email, String password, boolean active) {
    jdbcClient
        .sql(
            """
            insert into identity_schema.app_user (
                id, email_normalized, email_display, password_hash, display_name,
                active, created_at, updated_at
            ) values (
                :id, :email, :email, :passwordHash, :displayName, :active, now(), now()
            )
            """)
        .param("id", id)
        .param("email", email)
        .param("passwordHash", passwordEncoder.encode(password))
        .param("displayName", id.equals(USER_ID) ? "FreightPay Admin" : "MapleLine Operator")
        .param("active", active)
        .update();
  }

  private void insertMembership(UUID id, UUID tenantId, UUID userId, String role, boolean active) {
    jdbcClient
        .sql(
            """
            insert into identity_schema.tenant_membership (
                id, tenant_id, user_id, role, active, created_at, updated_at
            ) values (
                :id, :tenantId, :userId, :role, :active, now(), now()
            )
            """)
        .param("id", id)
        .param("tenantId", tenantId)
        .param("userId", userId)
        .param("role", role)
        .param("active", active)
        .update();
  }
}
