package com.freightpay.webhook.infra.security;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class WebhookSecretCipher {

  private static final int NONCE_BYTES = 12;
  private static final int AUTHENTICATION_TAG_BITS = 128;

  private final String encodedMasterKey;
  private final SecureRandom secureRandom = new SecureRandom();

  public WebhookSecretCipher(
      @Value("${freightpay.security.webhook.master-key:}") String encodedMasterKey) {
    this.encodedMasterKey = encodedMasterKey;
  }

  public String encrypt(String secret, Long tenantId, String publicKey) {
    try {
      byte[] nonce = new byte[NONCE_BYTES];
      secureRandom.nextBytes(nonce);
      Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
      cipher.init(
          Cipher.ENCRYPT_MODE,
          new SecretKeySpec(masterKey(), "AES"),
          new GCMParameterSpec(AUTHENTICATION_TAG_BITS, nonce));
      cipher.updateAAD(aad(tenantId, publicKey));
      byte[] encrypted = cipher.doFinal(secret.getBytes(StandardCharsets.UTF_8));
      return Base64.getUrlEncoder()
          .withoutPadding()
          .encodeToString(
              ByteBuffer.allocate(nonce.length + encrypted.length)
                  .put(nonce)
                  .put(encrypted)
                  .array());
    } catch (GeneralSecurityException exception) {
      throw new IllegalStateException("Webhook secret encryption failed", exception);
    }
  }

  public String decrypt(String ciphertext, Long tenantId, String publicKey) {
    try {
      byte[] combined = Base64.getUrlDecoder().decode(ciphertext);
      if (combined.length <= NONCE_BYTES) {
        throw new IllegalArgumentException("Webhook secret ciphertext is invalid");
      }
      byte[] nonce = new byte[NONCE_BYTES];
      byte[] encrypted = new byte[combined.length - NONCE_BYTES];
      System.arraycopy(combined, 0, nonce, 0, nonce.length);
      System.arraycopy(combined, nonce.length, encrypted, 0, encrypted.length);
      Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
      cipher.init(
          Cipher.DECRYPT_MODE,
          new SecretKeySpec(masterKey(), "AES"),
          new GCMParameterSpec(AUTHENTICATION_TAG_BITS, nonce));
      cipher.updateAAD(aad(tenantId, publicKey));
      return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
    } catch (GeneralSecurityException | IllegalArgumentException exception) {
      throw new IllegalStateException("Webhook secret decryption failed", exception);
    }
  }

  private byte[] masterKey() {
    try {
      byte[] key = Base64.getDecoder().decode(encodedMasterKey);
      if (key.length != 32) {
        throw new IllegalStateException("Webhook master key must contain 32 bytes");
      }
      return key;
    } catch (IllegalArgumentException exception) {
      throw new IllegalStateException("Webhook master key must be Base64 encoded", exception);
    }
  }

  private byte[] aad(Long tenantId, String publicKey) {
    return (tenantId + ":" + publicKey).getBytes(StandardCharsets.UTF_8);
  }
}
