package com.freightpay.invoice.domain.exception;

public class InvoiceConflictException extends RuntimeException {

  public InvoiceConflictException(String message) {
    super(message);
  }
}
