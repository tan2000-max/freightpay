package com.freightpay.refund.domain.service;

import com.freightpay.common.security.Sha256;
import com.freightpay.common.text.TextNormalizer;
import com.freightpay.refund.domain.dto.RefundAttempt;
import org.springframework.stereotype.Component;

@Component
public class RefundAttemptFactory {

  public RefundAttempt create(
      Long paymentId, String provider, String providerRefundId, long amountMinor, String reason) {
    String normalizedProvider = TextNormalizer.key(provider);
    String normalizedRefundId = TextNormalizer.display(providerRefundId);
    String normalizedReason = TextNormalizer.display(reason);
    if (paymentId == null || amountMinor <= 0) {
      throw new IllegalArgumentException("Payment ID and positive refund amount are required");
    }
    if (normalizedProvider == null || normalizedProvider.length() > 80) {
      throw new IllegalArgumentException("Provider is required and limited to 80 characters");
    }
    if (normalizedRefundId == null || normalizedRefundId.length() > 160) {
      throw new IllegalArgumentException(
          "Provider refund ID is required and limited to 160 characters");
    }
    if (normalizedReason == null || normalizedReason.length() > 500) {
      throw new IllegalArgumentException("Refund reason is required and limited to 500 characters");
    }
    String fingerprint =
        Sha256.hex(
            String.join(
                "\n",
                paymentId.toString(),
                normalizedProvider,
                normalizedRefundId,
                Long.toString(amountMinor),
                normalizedReason));
    return RefundAttempt.builder()
        .paymentId(paymentId)
        .provider(normalizedProvider)
        .providerRefundId(normalizedRefundId)
        .amountMinor(amountMinor)
        .reason(normalizedReason)
        .payloadFingerprint(fingerprint)
        .build();
  }
}
