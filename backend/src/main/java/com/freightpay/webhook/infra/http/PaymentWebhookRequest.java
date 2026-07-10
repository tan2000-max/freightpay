package com.freightpay.webhook.infra.http;

import com.freightpay.common.money.Currency;
import java.time.Instant;
import lombok.Data;

@Data
public class PaymentWebhookRequest {
  private String type;
  private String provider;
  private String providerPaymentId;
  private Long invoiceId;
  private Long sourceAccountId;
  private long amountMinor;
  private Currency currency;
  private Instant occurredAt;
}
