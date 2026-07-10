package com.freightpay.vendor.domain.service;

import lombok.Builder;
import lombok.Value;

@Builder
@Value
public class VendorSnapshot {
  Long vendorId;
  String name;
  String externalReference;
  String remittanceEmail;
}
