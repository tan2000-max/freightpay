package com.freightpay.webhook.domain.service;

import com.freightpay.payment.domain.dto.PaymentAttempt;
import com.freightpay.payment.domain.dto.PaymentResult;
import com.freightpay.payment.domain.entity.Payment;
import com.freightpay.payment.domain.exception.PaymentNotFoundException;
import com.freightpay.payment.domain.repository.PaymentRepository;
import com.freightpay.webhook.domain.dto.WebhookPaymentResult;
import com.freightpay.webhook.domain.entity.WebhookEvent;
import com.freightpay.webhook.domain.exception.WebhookIdempotencyConflictException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class WebhookEventResultFactory {

  private final PaymentRepository paymentRepository;

  public WebhookPaymentResult replay(WebhookEvent event, PaymentAttempt attempt) {
    if (!event.getPayloadFingerprint().equals(attempt.getPayloadFingerprint())) {
      throw new WebhookIdempotencyConflictException();
    }
    Payment payment =
        paymentRepository
            .findById(event.getPaymentId())
            .orElseThrow(() -> new PaymentNotFoundException(event.getPaymentId()));
    return new WebhookPaymentResult(new PaymentResult(payment, true), event.getHttpStatus());
  }
}
