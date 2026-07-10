package com.freightpay.refund.domain.query;

import com.freightpay.common.pagination.CursorCodec;
import com.freightpay.common.pagination.CursorConnection;
import com.freightpay.refund.domain.entity.Refund;
import com.freightpay.refund.domain.exception.RefundNotFoundException;
import com.freightpay.refund.domain.repository.RefundRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class RefundQueryService {

  private static final int DEFAULT_PAGE_SIZE = 25;
  private static final int MAX_PAGE_SIZE = 100;

  private final RefundRepository refundRepository;

  @Transactional(readOnly = true)
  public Refund find(Long refundId) {
    return refundRepository
        .findById(refundId)
        .orElseThrow(() -> new RefundNotFoundException(refundId));
  }

  @Transactional(readOnly = true)
  public CursorConnection<Refund> list(
      Integer first, String after, Long paymentId, Long invoiceId) {
    int requestedSize = first == null ? DEFAULT_PAGE_SIZE : first;
    if (requestedSize < 1 || requestedSize > MAX_PAGE_SIZE) {
      throw new IllegalArgumentException("Page size must be between 1 and 100");
    }
    Long afterId = after == null ? null : CursorCodec.decode(after);
    PageRequest pageRequest = PageRequest.of(0, requestedSize + 1);
    List<Refund> refunds;
    if (paymentId != null && invoiceId != null) {
      throw new IllegalArgumentException("Filter refunds by payment or invoice, not both");
    }
    if (paymentId == null && invoiceId == null) {
      refunds =
          afterId == null
              ? refundRepository.findByOrderByIdDesc(pageRequest)
              : refundRepository.findByIdLessThanOrderByIdDesc(afterId, pageRequest);
    } else if (paymentId != null) {
      refunds =
          afterId == null
              ? refundRepository.findByPaymentIdOrderByIdDesc(paymentId, pageRequest)
              : refundRepository.findByPaymentIdAndIdLessThanOrderByIdDesc(
                  paymentId, afterId, pageRequest);
    } else {
      refunds =
          afterId == null
              ? refundRepository.findByInvoiceIdOrderByIdDesc(invoiceId, pageRequest)
              : refundRepository.findByInvoiceIdAndIdLessThanOrderByIdDesc(
                  invoiceId, afterId, pageRequest);
    }
    return CursorConnection.from(refunds, requestedSize, Refund::getId);
  }
}
