package com.freightpay.identity.domain.dto;

import java.time.Instant;
import lombok.Builder;
import lombok.Data;

@Builder
@Data
public class SessionTokens {
  private String accessToken;
  private Instant accessTokenExpiresAt;
  private String refreshToken;
  private String csrfToken;
}
