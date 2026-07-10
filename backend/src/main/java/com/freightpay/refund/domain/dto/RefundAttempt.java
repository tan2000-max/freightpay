package com.freightpay.refund.domain.dto;

import lombok.Builder;
import lombok.Value;

@Builder
@Value
public class RefundAttempt {
  Long paymentId;
  String provider;
  String providerRefundId;
  long amountMinor;
  String reason;
  String payloadFingerprint;
}
