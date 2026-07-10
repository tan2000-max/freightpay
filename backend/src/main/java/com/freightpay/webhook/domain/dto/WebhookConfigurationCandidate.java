package com.freightpay.webhook.domain.dto;

import java.time.Instant;
import lombok.Builder;
import lombok.Value;

@Builder
@Value
public class WebhookConfigurationCandidate {
  Long tenantId;
  String publicKey;
  String currentSecretCiphertext;
  String previousSecretCiphertext;
  Instant previousValidUntil;
}
