package com.freightpay.payment.domain.service;

import com.freightpay.common.money.Currency;
import com.freightpay.common.security.Sha256;
import com.freightpay.common.text.TextNormalizer;
import com.freightpay.payment.domain.dto.PaymentAttempt;
import java.time.Instant;
import org.springframework.stereotype.Component;

@Component
public class PaymentAttemptFactory {

  public PaymentAttempt create(
      String provider,
      String providerPaymentId,
      Long invoiceId,
      Long sourceAccountId,
      long amountMinor,
      Currency currency,
      Instant occurredAt) {
    String normalizedProvider = TextNormalizer.key(provider);
    String normalizedPaymentId = TextNormalizer.display(providerPaymentId);
    if (normalizedProvider == null || normalizedProvider.length() > 80) {
      throw new IllegalArgumentException("Provider is required and limited to 80 characters");
    }
    if (normalizedPaymentId == null || normalizedPaymentId.length() > 160) {
      throw new IllegalArgumentException(
          "Provider payment ID is required and limited to 160 characters");
    }
    if (invoiceId == null
        || sourceAccountId == null
        || amountMinor <= 0
        || currency == null
        || occurredAt == null) {
      throw new IllegalArgumentException("Complete positive payment details are required");
    }

    String fingerprint =
        Sha256.hex(
            String.join(
                "\n",
                normalizedProvider,
                normalizedPaymentId,
                invoiceId.toString(),
                sourceAccountId.toString(),
                Long.toString(amountMinor),
                currency.name(),
                occurredAt.toString()));
    return PaymentAttempt.builder()
        .provider(normalizedProvider)
        .providerPaymentId(normalizedPaymentId)
        .invoiceId(invoiceId)
        .sourceAccountId(sourceAccountId)
        .amountMinor(amountMinor)
        .currency(currency)
        .occurredAt(occurredAt)
        .payloadFingerprint(fingerprint)
        .build();
  }
}
