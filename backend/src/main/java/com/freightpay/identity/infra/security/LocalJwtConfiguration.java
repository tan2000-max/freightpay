package com.freightpay.identity.infra.security;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

@Configuration(proxyBeanMethods = false)
@Profile("local")
public class LocalJwtConfiguration {

  private final KeyPair keyPair = generateKeyPair();

  @Bean
  JwtEncoder jwtEncoder() {
    return NimbusJwtEncoder.withKeyPair(
            (RSAPublicKey) keyPair.getPublic(), (RSAPrivateKey) keyPair.getPrivate())
        .algorithm(SignatureAlgorithm.RS256)
        .build();
  }

  @Bean
  JwtDecoder jwtDecoder(JwtProperties properties) {
    return JwtConfiguration.createDecoder((RSAPublicKey) keyPair.getPublic(), properties);
  }

  private KeyPair generateKeyPair() {
    try {
      KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
      generator.initialize(2048);
      return generator.generateKeyPair();
    } catch (NoSuchAlgorithmException exception) {
      throw new IllegalStateException("JVM does not support RSA", exception);
    }
  }
}
