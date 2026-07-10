package com.freightpay.vendor.domain.service;

import com.freightpay.vendor.domain.entity.Vendor;
import com.freightpay.vendor.domain.exception.VendorNotAvailableException;
import com.freightpay.vendor.domain.exception.VendorNotFoundException;
import com.freightpay.vendor.domain.repository.VendorRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class VendorService {

  private final VendorRepository vendorRepository;

  @Transactional(readOnly = true)
  public VendorSnapshot snapshot(UUID vendorId) {
    Vendor vendor =
        vendorRepository
            .findById(vendorId)
            .orElseThrow(() -> new VendorNotFoundException(vendorId));
    if (!vendor.isActive()) {
      throw new VendorNotAvailableException();
    }
    return VendorSnapshot.builder()
        .vendorId(vendor.getId())
        .name(vendor.getName())
        .externalReference(vendor.getExternalReference())
        .remittanceEmail(vendor.getRemittanceEmail())
        .build();
  }
}
