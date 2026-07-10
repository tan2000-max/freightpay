package com.freightpay.payment.domain.exception;

public class PaymentNotFoundException extends RuntimeException {

  public PaymentNotFoundException(Long paymentId) {
    super("Payment " + paymentId + " was not found");
  }
}
