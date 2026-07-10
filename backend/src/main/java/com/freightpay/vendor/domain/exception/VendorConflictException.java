package com.freightpay.vendor.domain.exception;

public class VendorConflictException extends RuntimeException {

  public VendorConflictException(String message) {
    super(message);
  }
}
