package com.freightpay.identity.infra.http;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.freightpay.identity.domain.dto.SessionTokens;
import com.freightpay.identity.domain.exception.ForbiddenException;
import com.freightpay.identity.domain.service.AuthService;
import jakarta.servlet.http.Cookie;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class AuthControllerTest {

  private AuthService authService;
  private ExactOriginCsrfProtection originCsrfProtection;
  private AuthRateLimiter authRateLimiter;
  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    authService = mock(AuthService.class);
    originCsrfProtection = mock(ExactOriginCsrfProtection.class);
    authRateLimiter = mock(AuthRateLimiter.class);
    mockMvc =
        MockMvcBuilders.standaloneSetup(
                new AuthController(authService, originCsrfProtection, authRateLimiter))
            .setControllerAdvice(new IdentityExceptionHandler())
            .build();
  }

  @Test
  void tenantSelectionUsesSecureRefreshAndCsrfCookiesWithoutReturningRefreshToken()
      throws Exception {
    when(authService.selectTenant(any())).thenReturn(sessionTokens("refresh-one", "csrf-one"));

    mockMvc
        .perform(
            post("/auth/select-tenant")
                .header(HttpHeaders.ORIGIN, "https://freightpay.example")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "tenantSelectionToken": "selection-jwt",
                      "membershipId": "50000000-0000-0000-0000-000000000005"
                    }
                    """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.accessToken").value("access-token"))
        .andExpect(jsonPath("$.refreshToken").doesNotExist())
        .andExpect(
            result -> {
              assertThat(result.getResponse().getHeaders(HttpHeaders.SET_COOKIE))
                  .anySatisfy(
                      cookie ->
                          assertThat(cookie)
                              .contains(
                                  "freightpay_refresh=refresh-one",
                                  "Path=/auth",
                                  "Max-Age=2592000",
                                  "Secure",
                                  "HttpOnly",
                                  "SameSite=Strict"))
                  .anySatisfy(
                      cookie ->
                          assertThat(cookie)
                              .contains(
                                  "freightpay_csrf=csrf-one",
                                  "Path=/auth",
                                  "Max-Age=2592000",
                                  "Secure",
                                  "SameSite=Strict")
                              .doesNotContain("HttpOnly"));
            });

    verify(originCsrfProtection).validateOrigin(any());
  }

  @Test
  void refreshRejectsCookieRequestWhenOriginOrCsrfValidationFails() throws Exception {
    doThrow(new ForbiddenException("Origin or CSRF token is invalid"))
        .when(originCsrfProtection)
        .validateCookieRequest(any());

    mockMvc
        .perform(
            post("/auth/refresh")
                .cookie(
                    new Cookie("freightpay_refresh", "northstar.refresh"),
                    new Cookie("freightpay_csrf", "csrf-one"))
                .header("X-CSRF-TOKEN", "csrf-one"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("FORBIDDEN"));
  }

  @Test
  void refreshRotatesTheCookieAndReturnsOnlyTheNewAccessToken() throws Exception {
    when(authService.refresh("northstar.refresh"))
        .thenReturn(sessionTokens("refresh-two", "csrf-two"));

    mockMvc
        .perform(
            post("/auth/refresh")
                .header(HttpHeaders.ORIGIN, "https://freightpay.example")
                .header("X-CSRF-TOKEN", "csrf-one")
                .cookie(
                    new Cookie("freightpay_refresh", "northstar.refresh"),
                    new Cookie("freightpay_csrf", "csrf-one")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.accessToken").value("access-token"))
        .andExpect(jsonPath("$.refreshToken").doesNotExist())
        .andExpect(
            result ->
                assertThat(result.getResponse().getHeaders(HttpHeaders.SET_COOKIE))
                    .anySatisfy(
                        cookie -> assertThat(cookie).contains("freightpay_refresh=refresh-two"))
                    .anySatisfy(cookie -> assertThat(cookie).contains("freightpay_csrf=csrf-two")));

    verify(authService).refresh("northstar.refresh");
  }

  private SessionTokens sessionTokens(String refreshToken, String csrfToken) {
    return SessionTokens.builder()
        .accessToken("access-token")
        .accessTokenExpiresAt(Instant.parse("2026-07-10T12:15:00Z"))
        .refreshToken(refreshToken)
        .csrfToken(csrfToken)
        .build();
  }
}
