package com.freightpay.vendor.domain.exception;

public class VendorNotAvailableException extends IllegalStateException {

  public VendorNotAvailableException() {
    super("Archived vendor cannot be used for a new invoice");
  }
}
