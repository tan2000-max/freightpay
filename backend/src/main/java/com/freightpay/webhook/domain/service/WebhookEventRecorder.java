package com.freightpay.webhook.domain.service;

import com.freightpay.common.idgen.IdGenerator;
import com.freightpay.payment.domain.dto.PaymentAttempt;
import com.freightpay.payment.domain.dto.PaymentResult;
import com.freightpay.payment.domain.entity.Payment;
import com.freightpay.payment.domain.entity.PaymentOutcome;
import com.freightpay.webhook.domain.dto.WebhookDelivery;
import com.freightpay.webhook.domain.dto.WebhookPaymentResult;
import com.freightpay.webhook.domain.entity.WebhookEvent;
import com.freightpay.webhook.domain.repository.WebhookEventRepository;
import java.time.Clock;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class WebhookEventRecorder {

  private final WebhookEventRepository webhookEventRepository;
  private final IdGenerator<Long> idGenerator;
  private final Clock clock;

  public WebhookPaymentResult record(
      WebhookDelivery delivery, PaymentAttempt attempt, PaymentResult result) {
    Payment payment = result.getPayment();
    int httpStatus = payment.getOutcome() == PaymentOutcome.APPLIED ? 200 : 422;
    WebhookEvent event = new WebhookEvent();
    event.setId(idGenerator.newId());
    event.setProvider(attempt.getProvider());
    event.setEventId(delivery.getEventId());
    event.setPayloadFingerprint(attempt.getPayloadFingerprint());
    event.setOutcomeCode(
        payment.getOutcome() == PaymentOutcome.APPLIED
            ? PaymentOutcome.APPLIED.name()
            : payment.getRejectionCode().name());
    event.setPaymentId(payment.getId());
    event.setHttpStatus(httpStatus);
    event.setCorrelationId(payment.getCorrelationId());
    event.setReceivedAt(delivery.getReceivedAt());
    event.setCompletedAt(Instant.now(clock));
    webhookEventRepository.saveAndFlush(event);
    return new WebhookPaymentResult(result, httpStatus);
  }
}
