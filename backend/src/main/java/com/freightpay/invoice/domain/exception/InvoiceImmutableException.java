package com.freightpay.invoice.domain.exception;

public class InvoiceImmutableException extends IllegalStateException {

  public InvoiceImmutableException() {
    super("Sent invoice financial fields are immutable");
  }
}
