package com.freightpay.support;

import com.freightpay.identity.infra.security.JwtConfiguration;
import com.freightpay.identity.infra.security.JwtProperties;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

@TestConfiguration(proxyBeanMethods = false)
public class TestJwtConfiguration {

  private static final KeyPair KEY_PAIR = generateKeyPair();

  @Bean
  JwtEncoder jwtEncoder() {
    return NimbusJwtEncoder.withKeyPair(
            (RSAPublicKey) KEY_PAIR.getPublic(), (RSAPrivateKey) KEY_PAIR.getPrivate())
        .algorithm(SignatureAlgorithm.RS256)
        .build();
  }

  @Bean
  JwtDecoder jwtDecoder(JwtProperties properties) {
    return JwtConfiguration.createDecoder((RSAPublicKey) KEY_PAIR.getPublic(), properties);
  }

  private static KeyPair generateKeyPair() {
    try {
      SecureRandom random = SecureRandom.getInstance("SHA1PRNG");
      random.setSeed("freightpay-test-rsa-key".getBytes(java.nio.charset.StandardCharsets.UTF_8));
      KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
      generator.initialize(2048, random);
      return generator.generateKeyPair();
    } catch (NoSuchAlgorithmException exception) {
      throw new IllegalStateException(
          "JVM does not support deterministic RSA test keys", exception);
    }
  }
}
