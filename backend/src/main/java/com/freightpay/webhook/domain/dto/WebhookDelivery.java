package com.freightpay.webhook.domain.dto;

import java.time.Instant;
import lombok.Builder;
import lombok.Value;

@Builder
@Value
public class WebhookDelivery {
  String eventId;
  Instant receivedAt;
}
