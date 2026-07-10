package com.freightpay.identity.infra.security;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "freightpay.security.jwt")
@Data
public class JwtProperties {
  private String issuer;
  private String audience;
  private String privateKey;
  private String publicKey;
}
