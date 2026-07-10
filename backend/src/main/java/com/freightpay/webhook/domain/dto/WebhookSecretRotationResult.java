package com.freightpay.webhook.domain.dto;

import java.time.Instant;
import lombok.Value;

@Value
public class WebhookSecretRotationResult {
  String publicKey;
  String secret;
  Instant previousValidUntil;
  Long correlationId;
}
