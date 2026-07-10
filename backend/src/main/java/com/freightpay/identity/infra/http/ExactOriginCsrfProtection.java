package com.freightpay.identity.infra.http;

import com.freightpay.identity.domain.exception.ForbiddenException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.util.WebUtils;

@Component
public class ExactOriginCsrfProtection {

  private final String allowedOrigin;

  public ExactOriginCsrfProtection(
      @Value("${freightpay.security.allowed-origin}") String allowedOrigin) {
    this.allowedOrigin = allowedOrigin;
  }

  public void validateOrigin(HttpServletRequest request) {
    if (!allowedOrigin.equals(request.getHeader("Origin"))) {
      throw new ForbiddenException("Origin or CSRF token is invalid");
    }
  }

  public void validateCookieRequest(HttpServletRequest request) {
    validateOrigin(request);
    Cookie csrfCookie = WebUtils.getCookie(request, AuthController.CSRF_COOKIE);
    String csrfHeader = request.getHeader(AuthController.CSRF_HEADER);
    if (csrfCookie == null
        || csrfHeader == null
        || !MessageDigest.isEqual(
            csrfCookie.getValue().getBytes(StandardCharsets.UTF_8),
            csrfHeader.getBytes(StandardCharsets.UTF_8))) {
      throw new ForbiddenException("Origin or CSRF token is invalid");
    }
  }
}
