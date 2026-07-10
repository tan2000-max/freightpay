package com.freightpay.invoice.domain.exception;

public class InvoiceNotFoundException extends RuntimeException {

  public InvoiceNotFoundException(Long invoiceId) {
    super("Invoice " + invoiceId + " was not found");
  }
}
