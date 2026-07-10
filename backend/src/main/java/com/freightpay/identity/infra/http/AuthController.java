package com.freightpay.identity.infra.http;

import com.freightpay.identity.domain.command.LoginCommand.LoginCommandData;
import com.freightpay.identity.domain.command.SelectTenantCommand.SelectTenantCommandData;
import com.freightpay.identity.domain.dto.LoginResult;
import com.freightpay.identity.domain.dto.SessionTokens;
import com.freightpay.identity.domain.exception.RevokedSessionException;
import com.freightpay.identity.domain.service.AuthService;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.WebUtils;

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {

  static final String REFRESH_COOKIE = "freightpay_refresh";
  static final String CSRF_COOKIE = "freightpay_csrf";
  static final String CSRF_HEADER = "X-CSRF-TOKEN";
  private static final Duration REFRESH_COOKIE_LIFETIME = Duration.ofDays(30);

  private final AuthService authService;
  private final ExactOriginCsrfProtection originCsrfProtection;
  private final AuthRateLimiter authRateLimiter;

  @PostMapping("/login")
  public LoginResult login(
      @Valid @RequestBody LoginRequest request, HttpServletRequest servletRequest) {
    authRateLimiter.checkLogin(request.getEmail(), servletRequest.getRemoteAddr());
    return authService.login(
        LoginCommandData.builder()
            .email(request.getEmail())
            .password(request.getPassword())
            .build());
  }

  @PostMapping("/select-tenant")
  public ResponseEntity<AuthSessionResponse> selectTenant(
      @Valid @RequestBody SelectTenantRequest request, HttpServletRequest servletRequest) {
    originCsrfProtection.validateOrigin(servletRequest);
    SessionTokens tokens =
        authService.selectTenant(
            SelectTenantCommandData.builder()
                .tenantSelectionToken(request.getTenantSelectionToken())
                .membershipId(request.getMembershipId())
                .build());
    return sessionResponse(tokens);
  }

  @PostMapping("/refresh")
  public ResponseEntity<AuthSessionResponse> refresh(HttpServletRequest request) {
    originCsrfProtection.validateCookieRequest(request);
    String refreshToken = requireRefreshToken(request);
    authRateLimiter.checkRefresh(refreshToken, request.getRemoteAddr());
    return sessionResponse(authService.refresh(refreshToken));
  }

  @PostMapping("/logout")
  public ResponseEntity<Void> logout(HttpServletRequest request) {
    originCsrfProtection.validateCookieRequest(request);
    authService.logout(requireRefreshToken(request));
    return ResponseEntity.noContent()
        .header(
            HttpHeaders.SET_COOKIE,
            refreshCookie("", Duration.ZERO).toString(),
            csrfCookie("", Duration.ZERO).toString())
        .build();
  }

  private ResponseEntity<AuthSessionResponse> sessionResponse(SessionTokens tokens) {
    return ResponseEntity.ok()
        .header(
            HttpHeaders.SET_COOKIE,
            refreshCookie(tokens.getRefreshToken(), REFRESH_COOKIE_LIFETIME).toString(),
            csrfCookie(tokens.getCsrfToken(), REFRESH_COOKIE_LIFETIME).toString())
        .body(
            AuthSessionResponse.builder()
                .accessToken(tokens.getAccessToken())
                .accessTokenExpiresAt(tokens.getAccessTokenExpiresAt())
                .build());
  }

  private String requireRefreshToken(HttpServletRequest request) {
    Cookie refreshCookie = WebUtils.getCookie(request, REFRESH_COOKIE);
    if (refreshCookie == null || refreshCookie.getValue().isBlank()) {
      throw new RevokedSessionException();
    }
    return refreshCookie.getValue();
  }

  private ResponseCookie refreshCookie(String value, Duration maxAge) {
    return ResponseCookie.from(REFRESH_COOKIE, value)
        .httpOnly(true)
        .secure(true)
        .sameSite("Strict")
        .path("/auth")
        .maxAge(maxAge)
        .build();
  }

  private ResponseCookie csrfCookie(String value, Duration maxAge) {
    return ResponseCookie.from(CSRF_COOKIE, value)
        .httpOnly(false)
        .secure(true)
        .sameSite("Strict")
        .path("/auth")
        .maxAge(maxAge)
        .build();
  }

  @Data
  public static class LoginRequest {
    @NotBlank @Email private String email;
    @NotBlank private String password;
  }

  @Data
  public static class SelectTenantRequest {
    @NotBlank private String tenantSelectionToken;
    @NotNull private UUID membershipId;
  }

  @lombok.Builder
  @Data
  public static class AuthSessionResponse {
    private String accessToken;
    private Instant accessTokenExpiresAt;
  }
}
