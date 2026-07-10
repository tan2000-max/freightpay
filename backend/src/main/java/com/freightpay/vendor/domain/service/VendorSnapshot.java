package com.freightpay.vendor.domain.service;

import java.util.UUID;
import lombok.Builder;
import lombok.Value;

@Builder
@Value
public class VendorSnapshot {
  UUID vendorId;
  String name;
  String externalReference;
  String remittanceEmail;
}
