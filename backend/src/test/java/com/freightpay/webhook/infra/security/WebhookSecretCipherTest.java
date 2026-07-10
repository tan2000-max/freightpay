package com.freightpay.webhook.infra.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class WebhookSecretCipherTest {

  private static final String MASTER_KEY = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";

  @Test
  void encryptsAndDecryptsWithinTheTenantAndPublicKeyBoundary() {
    WebhookSecretCipher cipher = new WebhookSecretCipher(MASTER_KEY);

    String ciphertext = cipher.encrypt("whsec_live", 1001L, "northstar");

    assertThat(ciphertext).doesNotContain("whsec_live");
    assertThat(cipher.decrypt(ciphertext, 1001L, "northstar")).isEqualTo("whsec_live");
    assertThatThrownBy(() -> cipher.decrypt(ciphertext, 1002L, "northstar"))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("Webhook secret decryption failed");
  }

  @Test
  void rejectsMalformedMasterKeyAtConstruction() {
    assertThatThrownBy(() -> new WebhookSecretCipher("not-base64"))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("Webhook master key must be Base64 encoded");
  }

  @Test
  void rejectsWrongLengthMasterKeyAtConstruction() {
    assertThatThrownBy(() -> new WebhookSecretCipher("c2hvcnQ="))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("Webhook master key must contain 32 bytes");
  }
}
