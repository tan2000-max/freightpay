package com.freightpay.vendor.domain.exception;

import java.util.UUID;

public class VendorNotFoundException extends RuntimeException {

  public VendorNotFoundException(UUID vendorId) {
    super("Vendor " + vendorId + " was not found");
  }
}
