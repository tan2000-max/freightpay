package com.freightpay.identity.infra.security;

import com.freightpay.common.idgen.IdGenerator;
import com.freightpay.identity.domain.exception.ForbiddenException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import lombok.Builder;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class JwtService {

  private static final Duration ACCESS_TOKEN_LIFETIME = Duration.ofMinutes(15);
  private static final Duration TENANT_SELECTION_TOKEN_LIFETIME = Duration.ofMinutes(5);
  private static final String TENANT_SELECTION_PURPOSE = "tenant_selection";

  private final JwtEncoder jwtEncoder;
  private final IdGenerator<Long> idGenerator;
  private final JwtDecoder jwtDecoder;
  private final JwtProperties properties;
  private final Clock clock;

  public String issueTenantSelectionToken(Long userId) {
    Instant issuedAt = clock.instant();
    JwtClaimsSet claims =
        baseClaims(userId, issuedAt, TENANT_SELECTION_TOKEN_LIFETIME)
            .claim("purpose", TENANT_SELECTION_PURPOSE)
            .build();
    return encode(claims);
  }

  public Long verifyTenantSelectionToken(String rawToken) {
    try {
      Jwt jwt = jwtDecoder.decode(rawToken);
      if (!TENANT_SELECTION_PURPOSE.equals(jwt.getClaimAsString("purpose"))) {
        throw new ForbiddenException("Tenant selection token is invalid");
      }
      return Long.valueOf(jwt.getSubject());
    } catch (JwtException | IllegalArgumentException exception) {
      throw new ForbiddenException("Tenant selection token is invalid");
    }
  }

  public IssuedAccessToken issueAccessToken(
      Long userId, Long membershipId, Long tenantId, String role, Long sessionId) {
    Instant issuedAt = clock.instant();
    Instant expiresAt = issuedAt.plus(ACCESS_TOKEN_LIFETIME);
    JwtClaimsSet claims =
        baseClaims(userId, issuedAt, ACCESS_TOKEN_LIFETIME)
            .claim("membership_id", membershipId.toString())
            .claim("tenant_id", tenantId.toString())
            .claim("role", role)
            .claim("sid", sessionId.toString())
            .build();
    return IssuedAccessToken.builder().value(encode(claims)).expiresAt(expiresAt).build();
  }

  private JwtClaimsSet.Builder baseClaims(Long userId, Instant issuedAt, Duration lifetime) {
    return JwtClaimsSet.builder()
        .issuer(properties.getIssuer())
        .audience(List.of(properties.getAudience()))
        .subject(userId.toString())
        .issuedAt(issuedAt)
        .notBefore(issuedAt)
        .expiresAt(issuedAt.plus(lifetime))
        .id(idGenerator.newId().toString());
  }

  private String encode(JwtClaimsSet claims) {
    JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256).type("JWT").build();
    return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
  }

  @Builder
  @Data
  public static class IssuedAccessToken {
    private String value;
    private Instant expiresAt;
  }
}
