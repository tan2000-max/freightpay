package com.freightpay.webhook.domain.service;

import com.freightpay.payment.domain.dto.PaymentAttempt;
import com.freightpay.webhook.domain.dto.WebhookDelivery;
import com.freightpay.webhook.domain.dto.WebhookPaymentResult;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class PaymentWebhookService {

  private final PaymentWebhookTransaction paymentWebhookTransaction;
  private final PaymentWebhookRecoveryService paymentWebhookRecoveryService;

  public WebhookPaymentResult process(WebhookDelivery delivery, PaymentAttempt attempt) {
    try {
      return paymentWebhookTransaction.process(delivery, attempt);
    } catch (DataIntegrityViolationException exception) {
      return paymentWebhookRecoveryService.recover(delivery, attempt, exception);
    }
  }
}
