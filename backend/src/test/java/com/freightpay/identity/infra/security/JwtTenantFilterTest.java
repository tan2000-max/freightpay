package com.freightpay.identity.infra.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.freightpay.common.multitenant.TenantContextThreadLocal;
import com.freightpay.common.multitenant.TenantIdentifierResolver;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

class JwtTenantFilterTest {

  private static final Long USER_ID = 3003L;
  private static final Long MEMBERSHIP_ID = 5005L;
  private static final Long TENANT_ID = 1001L;
  private static final Long SESSION_ID = 7007L;

  @AfterEach
  void clearSecurityContext() {
    SecurityContextHolder.clearContext();
    TenantContextThreadLocal.clear();
  }

  @Test
  void installsJwtMembershipForTheRequestAndAlwaysClearsIt() throws Exception {
    TenantIdentifierResolver resolver = new TenantIdentifierResolver();
    JwtTenantFilter filter = new JwtTenantFilter(resolver);
    SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(accessJwt()));
    AtomicBoolean requestReached = new AtomicBoolean();

    filter.doFilter(
        new MockHttpServletRequest(),
        new MockHttpServletResponse(),
        (request, response) -> {
          requestReached.set(true);
          assertThat(TenantContextThreadLocal.requireTenantContext().getTenantId())
              .isEqualTo(TENANT_ID);
          assertThat(TenantContextThreadLocal.requireTenantContext().getUserId())
              .isEqualTo(USER_ID);
          assertThat(TenantContextThreadLocal.requireTenantContext().getRoles())
              .containsExactly("AP_ADMIN");
          assertThat(resolver.resolveCurrentTenantIdentifier()).isEqualTo(TENANT_ID);
        });

    assertThat(requestReached).isTrue();
    assertThat(TenantContextThreadLocal.getTenantContext()).isNull();
    assertThat(resolver.resolveCurrentTenantIdentifier())
        .isEqualTo(TenantIdentifierResolver.UNSCOPED_TENANT_ID);
  }

  @Test
  void bearerTokenWithoutMembershipClaimsIsRejectedBeforeTheRequestRuns() throws Exception {
    TenantIdentifierResolver resolver = new TenantIdentifierResolver();
    JwtTenantFilter filter = new JwtTenantFilter(resolver);
    Jwt selectionJwt =
        Jwt.withTokenValue("selection")
            .header("alg", "RS256")
            .subject(USER_ID.toString())
            .issuedAt(Instant.now())
            .expiresAt(Instant.now().plusSeconds(300))
            .claim("purpose", "tenant_selection")
            .build();
    SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(selectionJwt));
    AtomicBoolean requestReached = new AtomicBoolean();
    MockHttpServletResponse response = new MockHttpServletResponse();

    filter.doFilter(
        new MockHttpServletRequest(),
        response,
        (request, servletResponse) -> requestReached.set(true));

    assertThat(response.getStatus()).isEqualTo(401);
    assertThat(requestReached).isFalse();
    assertThat(TenantContextThreadLocal.getTenantContext()).isNull();
  }

  private Jwt accessJwt() {
    Instant now = Instant.now();
    return Jwt.withTokenValue("access")
        .header("alg", "RS256")
        .issuer("freightpay")
        .audience(java.util.List.of("freightpay-api"))
        .subject(USER_ID.toString())
        .issuedAt(now)
        .notBefore(now)
        .expiresAt(now.plusSeconds(900))
        .jti("8008")
        .claim("membership_id", MEMBERSHIP_ID.toString())
        .claim("tenant_id", TENANT_ID.toString())
        .claim("role", "AP_ADMIN")
        .claim("sid", SESSION_ID.toString())
        .build();
  }
}
