package com.freightpay.payment.domain.dto;

import com.freightpay.common.money.Currency;
import java.time.Instant;
import lombok.Builder;
import lombok.Value;

@Builder
@Value
public class PaymentAttempt {
  String provider;
  String providerPaymentId;
  Long invoiceId;
  Long sourceAccountId;
  long amountMinor;
  Currency currency;
  Instant occurredAt;
  String payloadFingerprint;
}
