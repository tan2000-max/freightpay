package com.freightpay.payment.domain.exception;

public class PaymentIdempotencyConflictException extends RuntimeException {

  public PaymentIdempotencyConflictException() {
    super("Provider payment identity was already used with a different payload");
  }
}
