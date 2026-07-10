package com.freightpay.webhook.domain.exception;

public class WebhookAuthenticationException extends RuntimeException {

  public WebhookAuthenticationException() {
    super("Webhook authentication failed");
  }
}
