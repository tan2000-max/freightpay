package com.freightpay.payment.domain.query;

import com.freightpay.common.pagination.CursorCodec;
import com.freightpay.common.pagination.CursorConnection;
import com.freightpay.payment.domain.entity.Payment;
import com.freightpay.payment.domain.exception.PaymentNotFoundException;
import com.freightpay.payment.domain.repository.PaymentRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class PaymentQueryService {

  private static final int DEFAULT_PAGE_SIZE = 25;
  private static final int MAX_PAGE_SIZE = 100;

  private final PaymentRepository paymentRepository;

  @Transactional(readOnly = true)
  public Payment find(Long paymentId) {
    return paymentRepository
        .findById(paymentId)
        .orElseThrow(() -> new PaymentNotFoundException(paymentId));
  }

  @Transactional(readOnly = true)
  public CursorConnection<Payment> list(Integer first, String after, Long invoiceId) {
    int requestedSize = first == null ? DEFAULT_PAGE_SIZE : first;
    if (requestedSize < 1 || requestedSize > MAX_PAGE_SIZE) {
      throw new IllegalArgumentException("Page size must be between 1 and 100");
    }
    Long afterId = after == null ? null : CursorCodec.decode(after);
    PageRequest pageRequest = PageRequest.of(0, requestedSize + 1);
    List<Payment> payments;
    if (invoiceId == null) {
      payments =
          afterId == null
              ? paymentRepository.findByOrderByIdDesc(pageRequest)
              : paymentRepository.findByIdLessThanOrderByIdDesc(afterId, pageRequest);
    } else {
      payments =
          afterId == null
              ? paymentRepository.findByInvoiceIdOrderByIdDesc(invoiceId, pageRequest)
              : paymentRepository.findByInvoiceIdAndIdLessThanOrderByIdDesc(
                  invoiceId, afterId, pageRequest);
    }
    return CursorConnection.from(payments, requestedSize, Payment::getId);
  }
}
