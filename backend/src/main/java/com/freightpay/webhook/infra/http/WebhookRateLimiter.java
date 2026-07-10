package com.freightpay.webhook.infra.http;

import com.freightpay.common.security.Sha256;
import com.freightpay.webhook.domain.exception.WebhookRateLimitException;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.stereotype.Component;

@Component
public class WebhookRateLimiter {

  private static final int REQUEST_LIMIT = 120;

  private final Cache<String, AtomicInteger> attempts =
      Caffeine.newBuilder().maximumSize(20_000).expireAfterWrite(Duration.ofMinutes(5)).build();

  public void check(String tenantPublicKey, String clientAddress) {
    String key = Sha256.hex(String.valueOf(tenantPublicKey) + "\n" + clientAddress);
    int count =
        attempts.asMap().computeIfAbsent(key, ignored -> new AtomicInteger()).incrementAndGet();
    if (count > REQUEST_LIMIT) {
      throw new WebhookRateLimitException();
    }
  }
}
