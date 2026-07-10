package com.freightpay.refund.domain.exception;

public class RefundIdempotencyConflictException extends RuntimeException {

  public RefundIdempotencyConflictException() {
    super("Provider refund identity was already used with a different payload");
  }
}
