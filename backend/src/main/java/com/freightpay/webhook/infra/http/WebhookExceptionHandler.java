package com.freightpay.webhook.infra.http;

import com.freightpay.payment.domain.exception.PaymentIdempotencyConflictException;
import com.freightpay.webhook.domain.exception.WebhookAuthenticationException;
import com.freightpay.webhook.domain.exception.WebhookIdempotencyConflictException;
import com.freightpay.webhook.domain.exception.WebhookPayloadException;
import com.freightpay.webhook.domain.exception.WebhookRateLimitException;
import lombok.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes = PaymentWebhookController.class)
public class WebhookExceptionHandler {

  @ExceptionHandler(WebhookAuthenticationException.class)
  ResponseEntity<ErrorResponse> authenticationFailed() {
    return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
        .body(new ErrorResponse("WEBHOOK_AUTHENTICATION_FAILED", "Webhook authentication failed"));
  }

  @ExceptionHandler(WebhookPayloadException.class)
  ResponseEntity<ErrorResponse> invalidPayload(WebhookPayloadException exception) {
    return ResponseEntity.badRequest()
        .body(new ErrorResponse("INVALID_WEBHOOK_PAYLOAD", exception.getMessage()));
  }

  @ExceptionHandler({
    WebhookIdempotencyConflictException.class,
    PaymentIdempotencyConflictException.class
  })
  ResponseEntity<ErrorResponse> idempotencyConflict(RuntimeException exception) {
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(new ErrorResponse("IDEMPOTENCY_CONFLICT", exception.getMessage()));
  }

  @ExceptionHandler(WebhookRateLimitException.class)
  ResponseEntity<ErrorResponse> rateLimited(WebhookRateLimitException exception) {
    return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
        .body(new ErrorResponse("RATE_LIMITED", exception.getMessage()));
  }

  @Value
  static class ErrorResponse {
    String code;
    String message;
  }
}
