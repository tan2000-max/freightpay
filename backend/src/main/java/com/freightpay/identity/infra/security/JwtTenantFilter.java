package com.freightpay.identity.infra.security;

import com.freightpay.common.multitenant.TenantContext;
import com.freightpay.common.multitenant.TenantContextThreadLocal;
import com.freightpay.common.multitenant.TenantIdentifierResolver;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@RequiredArgsConstructor
public class JwtTenantFilter extends OncePerRequestFilter {

  private final TenantIdentifierResolver tenantIdentifierResolver;

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (!(authentication instanceof JwtAuthenticationToken jwtAuthentication)) {
      filterChain.doFilter(request, response);
      return;
    }

    TenantContext tenantContext;
    try {
      String role = jwtAuthentication.getToken().getClaimAsString("role");
      tenantContext =
          TenantContext.builder()
              .userId(UUID.fromString(jwtAuthentication.getToken().getSubject()))
              .membershipId(
                  UUID.fromString(jwtAuthentication.getToken().getClaimAsString("membership_id")))
              .tenantId(UUID.fromString(jwtAuthentication.getToken().getClaimAsString("tenant_id")))
              .sessionId(UUID.fromString(jwtAuthentication.getToken().getClaimAsString("sid")))
              .roles(Set.of(role))
              .build();
    } catch (IllegalArgumentException | NullPointerException exception) {
      response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
      return;
    }

    if (TenantContextThreadLocal.getTenantContext() != null
        || !TenantIdentifierResolver.UNSCOPED_TENANT_ID.equals(
            tenantIdentifierResolver.resolveCurrentTenantIdentifier())) {
      throw new IllegalStateException("Tenant context is already installed");
    }

    try {
      TenantContextThreadLocal.setTenantContext(tenantContext);
      tenantIdentifierResolver.setTenantId(tenantContext.getTenantId());
      filterChain.doFilter(request, response);
    } finally {
      TenantContextThreadLocal.clear();
      tenantIdentifierResolver.clear();
    }
  }
}
