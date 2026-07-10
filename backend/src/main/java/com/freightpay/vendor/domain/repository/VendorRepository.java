package com.freightpay.vendor.domain.repository;

import com.freightpay.common.repository.FreightPayRepository;
import com.freightpay.vendor.domain.entity.Vendor;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;

public interface VendorRepository extends FreightPayRepository<Vendor, UUID> {

  boolean existsByExternalReferenceNormalized(String externalReferenceNormalized);

  boolean existsByExternalReferenceNormalizedAndIdNot(
      String externalReferenceNormalized, UUID vendorId);

  List<Vendor> findByOrderByIdAsc(Pageable pageable);

  List<Vendor> findByIdGreaterThanOrderByIdAsc(UUID id, Pageable pageable);

  List<Vendor> findByActiveOrderByIdAsc(boolean active, Pageable pageable);

  List<Vendor> findByActiveAndIdGreaterThanOrderByIdAsc(boolean active, UUID id, Pageable pageable);
}
