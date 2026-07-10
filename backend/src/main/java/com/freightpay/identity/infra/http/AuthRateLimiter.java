package com.freightpay.identity.infra.http;

import com.freightpay.identity.domain.exception.RateLimitExceededException;
import com.freightpay.identity.domain.service.RefreshTokenService;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class AuthRateLimiter {

  private static final int LOGIN_LIMIT = 10;
  private static final int REFRESH_LIMIT = 60;

  private final Cache<String, AtomicInteger> attempts =
      Caffeine.newBuilder().maximumSize(20_000).expireAfterWrite(Duration.ofMinutes(15)).build();
  private final RefreshTokenService refreshTokenService;

  public void checkLogin(String email, String clientAddress) {
    enforce("login:email:" + refreshTokenService.hash(normalized(email)), LOGIN_LIMIT);
    enforce("login:ip:" + refreshTokenService.hash(normalized(clientAddress)), LOGIN_LIMIT);
  }

  public void checkRefresh(String refreshToken, String clientAddress) {
    enforce("refresh:session:" + refreshTokenService.hash(normalized(refreshToken)), REFRESH_LIMIT);
    enforce("refresh:ip:" + refreshTokenService.hash(normalized(clientAddress)), REFRESH_LIMIT);
  }

  private void enforce(String key, int limit) {
    int attemptsForKey =
        attempts.asMap().computeIfAbsent(key, ignored -> new AtomicInteger()).incrementAndGet();
    if (attemptsForKey > limit) {
      throw new RateLimitExceededException();
    }
  }

  private String normalized(String value) {
    return value == null ? "unknown" : value.trim().toLowerCase(Locale.ROOT);
  }
}
