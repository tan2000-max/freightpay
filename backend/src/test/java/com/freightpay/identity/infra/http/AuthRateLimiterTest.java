package com.freightpay.identity.infra.http;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.freightpay.identity.domain.exception.RateLimitExceededException;
import com.freightpay.identity.domain.service.RefreshTokenService;
import org.junit.jupiter.api.Test;

class AuthRateLimiterTest {

  @Test
  void loginLimitIsBoundedByNormalizedEmailAndClientAddress() {
    AuthRateLimiter limiter = new AuthRateLimiter(new RefreshTokenService());

    for (int attempt = 0; attempt < 10; attempt++) {
      assertThatCode(() -> limiter.checkLogin(" Admin@Example.Test ", "127.0.0.1"))
          .doesNotThrowAnyException();
    }

    assertThatThrownBy(() -> limiter.checkLogin("admin@example.test", "127.0.0.1"))
        .isInstanceOf(RateLimitExceededException.class);
  }
}
