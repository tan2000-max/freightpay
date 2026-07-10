package com.freightpay.webhook.domain.exception;

public class WebhookIdempotencyConflictException extends RuntimeException {

  public WebhookIdempotencyConflictException() {
    super("Webhook event identity was already used with a different payload");
  }
}
