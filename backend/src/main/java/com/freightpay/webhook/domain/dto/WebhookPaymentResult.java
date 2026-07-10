package com.freightpay.webhook.domain.dto;

import com.freightpay.payment.domain.dto.PaymentResult;
import lombok.Value;

@Value
public class WebhookPaymentResult {
  PaymentResult paymentResult;
  int httpStatus;
}
