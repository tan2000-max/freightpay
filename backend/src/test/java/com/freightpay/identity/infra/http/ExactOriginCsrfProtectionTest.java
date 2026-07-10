package com.freightpay.identity.infra.http;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.freightpay.identity.domain.exception.ForbiddenException;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

class ExactOriginCsrfProtectionTest {

  private final ExactOriginCsrfProtection protection =
      new ExactOriginCsrfProtection("https://freightpay.example");

  @Test
  void exactOriginAndMatchingDoubleSubmitTokenAreAccepted() {
    MockHttpServletRequest request = request("https://freightpay.example", "csrf-token");

    assertThatCode(() -> protection.validateCookieRequest(request)).doesNotThrowAnyException();
  }

  @Test
  void mismatchedOriginOrCsrfTokenIsRejected() {
    assertThatThrownBy(
            () ->
                protection.validateCookieRequest(request("https://attacker.example", "csrf-token")))
        .isInstanceOf(ForbiddenException.class);

    MockHttpServletRequest mismatchedToken = request("https://freightpay.example", "other-token");
    mismatchedToken.removeHeader(AuthController.CSRF_HEADER);
    mismatchedToken.addHeader(AuthController.CSRF_HEADER, "csrf-token");
    assertThatThrownBy(() -> protection.validateCookieRequest(mismatchedToken))
        .isInstanceOf(ForbiddenException.class);
  }

  private MockHttpServletRequest request(String origin, String csrfToken) {
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.addHeader("Origin", origin);
    request.addHeader(AuthController.CSRF_HEADER, csrfToken);
    request.setCookies(new Cookie(AuthController.CSRF_COOKIE, csrfToken));
    return request;
  }
}
