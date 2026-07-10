package com.freightpay.identity.infra.security;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.converter.RsaKeyConverters;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

@Configuration(proxyBeanMethods = false)
@Profile("!test & !local")
@RequiredArgsConstructor
public class JwtConfiguration {

  private final JwtProperties properties;

  @Bean
  JwtEncoder jwtEncoder() {
    RSAPublicKey publicKey = readPublicKey(properties.getPublicKey());
    RSAPrivateKey privateKey = readPrivateKey(properties.getPrivateKey());
    return NimbusJwtEncoder.withKeyPair(publicKey, privateKey)
        .algorithm(SignatureAlgorithm.RS256)
        .build();
  }

  @Bean
  JwtDecoder jwtDecoder() {
    return createDecoder(readPublicKey(properties.getPublicKey()), properties);
  }

  public static JwtDecoder createDecoder(RSAPublicKey publicKey, JwtProperties properties) {
    NimbusJwtDecoder decoder =
        NimbusJwtDecoder.withPublicKey(publicKey)
            .signatureAlgorithm(SignatureAlgorithm.RS256)
            .build();
    decoder.setJwtValidator(
        JwtValidators.createDefaultWithValidators(
            List.of(
                new JwtIssuerValidator(properties.getIssuer()),
                new JwtClaimValidator<List<String>>(
                    "aud",
                    audience -> audience != null && audience.contains(properties.getAudience())),
                new JwtClaimValidator<String>("jti", id -> id != null && !id.isBlank()))));
    return decoder;
  }

  private RSAPrivateKey readPrivateKey(String pem) {
    requirePem(pem, "FREIGHTPAY_JWT_PRIVATE_KEY");
    return RsaKeyConverters.pkcs8()
        .convert(new ByteArrayInputStream(pem.getBytes(StandardCharsets.UTF_8)));
  }

  private RSAPublicKey readPublicKey(String pem) {
    requirePem(pem, "FREIGHTPAY_JWT_PUBLIC_KEY");
    return RsaKeyConverters.x509()
        .convert(new ByteArrayInputStream(pem.getBytes(StandardCharsets.UTF_8)));
  }

  private void requirePem(String pem, String environmentVariable) {
    if (pem == null || pem.isBlank()) {
      throw new IllegalStateException(environmentVariable + " is required");
    }
  }
}
