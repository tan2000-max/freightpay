package com.freightpay.identity.domain.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import lombok.Builder;
import lombok.Data;
import org.springframework.stereotype.Component;

@Component
public class RefreshTokenService {

  private static final int TOKEN_BYTES = 32;
  private final SecureRandom secureRandom = new SecureRandom();

  public TokenMaterial issue(String tenantPublicKey) {
    String token = tenantPublicKey + "." + randomUrlToken(TOKEN_BYTES);
    return TokenMaterial.builder()
        .rawToken(token)
        .tokenHash(hash(token))
        .csrfToken(randomUrlToken(TOKEN_BYTES))
        .build();
  }

  public String tenantPublicKey(String rawToken) {
    if (rawToken == null) {
      throw new IllegalArgumentException("Refresh token is invalid");
    }
    int separator = rawToken.indexOf('.');
    if (separator < 1 || separator == rawToken.length() - 1) {
      throw new IllegalArgumentException("Refresh token is invalid");
    }
    return rawToken.substring(0, separator);
  }

  public String hash(String rawToken) {
    try {
      byte[] digest =
          MessageDigest.getInstance("SHA-256").digest(rawToken.getBytes(StandardCharsets.UTF_8));
      return java.util.HexFormat.of().formatHex(digest);
    } catch (NoSuchAlgorithmException exception) {
      throw new IllegalStateException("JVM does not support SHA-256", exception);
    }
  }

  private String randomUrlToken(int byteCount) {
    byte[] value = new byte[byteCount];
    secureRandom.nextBytes(value);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(value);
  }

  @Builder
  @Data
  public static class TokenMaterial {
    private String rawToken;
    private String tokenHash;
    private String csrfToken;
  }
}
