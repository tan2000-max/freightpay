package com.freightpay.vendor.domain.repository;

import com.freightpay.common.repository.FreightPayRepository;
import com.freightpay.vendor.domain.entity.Vendor;
import java.util.List;
import org.springframework.data.domain.Pageable;

public interface VendorRepository extends FreightPayRepository<Vendor, Long> {

  boolean existsByExternalReferenceNormalized(String externalReferenceNormalized);

  boolean existsByExternalReferenceNormalizedAndIdNot(
      String externalReferenceNormalized, Long vendorId);

  List<Vendor> findByOrderByIdAsc(Pageable pageable);

  List<Vendor> findByIdGreaterThanOrderByIdAsc(Long id, Pageable pageable);

  List<Vendor> findByActiveOrderByIdAsc(boolean active, Pageable pageable);

  List<Vendor> findByActiveAndIdGreaterThanOrderByIdAsc(boolean active, Long id, Pageable pageable);
}
