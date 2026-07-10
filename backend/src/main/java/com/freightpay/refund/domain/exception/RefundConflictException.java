package com.freightpay.refund.domain.exception;

public class RefundConflictException extends IllegalStateException {

  public RefundConflictException(String message) {
    super(message);
  }
}
