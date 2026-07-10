package com.freightpay.webhook.domain.exception;

public class WebhookRateLimitException extends RuntimeException {

  public WebhookRateLimitException() {
    super("Too many webhook requests");
  }
}
