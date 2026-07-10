package com.freightpay.vendor.domain.exception;

public class VendorNotFoundException extends RuntimeException {

  public VendorNotFoundException(Long vendorId) {
    super("Vendor " + vendorId + " was not found");
  }
}
