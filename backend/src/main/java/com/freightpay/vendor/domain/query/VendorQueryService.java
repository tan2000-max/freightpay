package com.freightpay.vendor.domain.query;

import com.freightpay.common.pagination.CursorCodec;
import com.freightpay.common.pagination.CursorConnection;
import com.freightpay.vendor.domain.entity.Vendor;
import com.freightpay.vendor.domain.exception.VendorNotFoundException;
import com.freightpay.vendor.domain.repository.VendorRepository;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class VendorQueryService {

  private static final int DEFAULT_PAGE_SIZE = 25;
  private static final int MAX_PAGE_SIZE = 100;

  private final VendorRepository vendorRepository;

  @Transactional(readOnly = true)
  public Vendor find(UUID vendorId) {
    return vendorRepository
        .findById(vendorId)
        .orElseThrow(() -> new VendorNotFoundException(vendorId));
  }

  @Transactional(readOnly = true)
  public CursorConnection<Vendor> list(Integer first, String after, Boolean active) {
    int requestedSize = first == null ? DEFAULT_PAGE_SIZE : first;
    if (requestedSize < 1 || requestedSize > MAX_PAGE_SIZE) {
      throw new IllegalArgumentException("Page size must be between 1 and 100");
    }
    UUID afterId = after == null ? null : CursorCodec.decode(after);
    PageRequest pageRequest = PageRequest.of(0, requestedSize + 1);
    List<Vendor> vendors;
    if (active == null) {
      vendors =
          afterId == null
              ? vendorRepository.findByOrderByIdAsc(pageRequest)
              : vendorRepository.findByIdGreaterThanOrderByIdAsc(afterId, pageRequest);
    } else {
      vendors =
          afterId == null
              ? vendorRepository.findByActiveOrderByIdAsc(active, pageRequest)
              : vendorRepository.findByActiveAndIdGreaterThanOrderByIdAsc(
                  active, afterId, pageRequest);
    }
    return CursorConnection.from(vendors, requestedSize, Vendor::getId);
  }
}
