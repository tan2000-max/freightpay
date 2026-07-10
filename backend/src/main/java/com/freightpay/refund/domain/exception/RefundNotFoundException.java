package com.freightpay.refund.domain.exception;

public class RefundNotFoundException extends RuntimeException {

  public RefundNotFoundException(Long refundId) {
    super("Refund " + refundId + " was not found");
  }
}
