package com.freightpay.webhook.domain.service;

import com.freightpay.payment.domain.dto.PaymentAttempt;
import com.freightpay.payment.domain.dto.PaymentResult;
import com.freightpay.payment.domain.entity.Payment;
import com.freightpay.payment.domain.exception.PaymentIdempotencyConflictException;
import com.freightpay.payment.domain.repository.PaymentRepository;
import com.freightpay.webhook.domain.dto.WebhookDelivery;
import com.freightpay.webhook.domain.dto.WebhookPaymentResult;
import com.freightpay.webhook.domain.entity.WebhookEvent;
import com.freightpay.webhook.domain.repository.WebhookEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class PaymentWebhookRecoveryService {

  private final WebhookEventRepository webhookEventRepository;
  private final PaymentRepository paymentRepository;
  private final WebhookEventResultFactory webhookEventResultFactory;
  private final WebhookEventRecorder webhookEventRecorder;

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public WebhookPaymentResult recover(
      WebhookDelivery delivery,
      PaymentAttempt attempt,
      DataIntegrityViolationException originalFailure) {
    WebhookEvent event =
        webhookEventRepository
            .findByProviderAndEventId(attempt.getProvider(), delivery.getEventId())
            .orElse(null);
    if (event != null) {
      return webhookEventResultFactory.replay(event, attempt);
    }
    Payment payment =
        paymentRepository
            .findByProviderAndProviderPaymentId(
                attempt.getProvider(), attempt.getProviderPaymentId())
            .orElseThrow(() -> originalFailure);
    if (!payment.getPayloadFingerprint().equals(attempt.getPayloadFingerprint())) {
      throw new PaymentIdempotencyConflictException();
    }
    return webhookEventRecorder.record(delivery, attempt, new PaymentResult(payment, true));
  }
}
