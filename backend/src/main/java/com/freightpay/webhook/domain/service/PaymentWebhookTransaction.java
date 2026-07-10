package com.freightpay.webhook.domain.service;

import com.freightpay.payment.domain.dto.PaymentAttempt;
import com.freightpay.payment.domain.dto.PaymentResult;
import com.freightpay.payment.domain.service.PaymentProcessingTransaction;
import com.freightpay.webhook.domain.dto.WebhookDelivery;
import com.freightpay.webhook.domain.dto.WebhookPaymentResult;
import com.freightpay.webhook.domain.entity.WebhookEvent;
import com.freightpay.webhook.domain.repository.WebhookEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class PaymentWebhookTransaction {

  private final WebhookEventRepository webhookEventRepository;
  private final WebhookEventResultFactory webhookEventResultFactory;
  private final WebhookEventRecorder webhookEventRecorder;
  private final PaymentProcessingTransaction paymentProcessingTransaction;

  @Transactional
  public WebhookPaymentResult process(WebhookDelivery delivery, PaymentAttempt attempt) {
    WebhookEvent existing =
        webhookEventRepository
            .findByProviderAndEventId(attempt.getProvider(), delivery.getEventId())
            .orElse(null);
    if (existing != null) {
      return webhookEventResultFactory.replay(existing, attempt);
    }
    PaymentResult paymentResult = paymentProcessingTransaction.apply(attempt);
    return webhookEventRecorder.record(delivery, attempt, paymentResult);
  }
}
