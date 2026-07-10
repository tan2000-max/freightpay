package com.freightpay.webhook.infra.security;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

@Component
public class HmacVerifier {

  public boolean verify(
      String secret, long timestamp, String eventId, byte[] exactBody, String suppliedSignature) {
    if (suppliedSignature == null || !suppliedSignature.matches("v1=[0-9a-f]{64}")) {
      return false;
    }
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
      mac.update(("v1:" + timestamp + ":" + eventId + ":").getBytes(StandardCharsets.UTF_8));
      byte[] expected = mac.doFinal(exactBody);
      byte[] supplied = HexFormat.of().parseHex(suppliedSignature.substring(3));
      return MessageDigest.isEqual(expected, supplied);
    } catch (GeneralSecurityException exception) {
      throw new IllegalStateException("JVM does not support webhook HMAC verification", exception);
    }
  }
}
