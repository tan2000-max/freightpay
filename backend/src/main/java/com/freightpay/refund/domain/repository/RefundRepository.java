package com.freightpay.refund.domain.repository;

import com.freightpay.common.repository.FreightPayRepository;
import com.freightpay.refund.domain.entity.Refund;
import com.freightpay.refund.domain.entity.RefundOutcome;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;

public interface RefundRepository extends FreightPayRepository<Refund, Long> {

  List<Refund> findByOrderByIdDesc(Pageable pageable);

  List<Refund> findByIdLessThanOrderByIdDesc(Long refundId, Pageable pageable);

  List<Refund> findByPaymentIdOrderByIdDesc(Long paymentId, Pageable pageable);

  List<Refund> findByPaymentIdAndIdLessThanOrderByIdDesc(
      Long paymentId, Long refundId, Pageable pageable);

  List<Refund> findByInvoiceIdOrderByIdDesc(Long invoiceId, Pageable pageable);

  List<Refund> findByInvoiceIdAndIdLessThanOrderByIdDesc(
      Long invoiceId, Long refundId, Pageable pageable);

  Optional<Refund> findByProviderAndProviderRefundId(String provider, String providerRefundId);

  List<Refund> findByPaymentIdAndOutcomeOrderByCreatedAtAsc(Long paymentId, RefundOutcome outcome);

  List<Refund> findByInvoiceIdAndOutcomeOrderByCreatedAtAsc(Long invoiceId, RefundOutcome outcome);

  List<Refund> findByInvoiceIdInAndOutcomeOrderByCreatedAtAsc(
      List<Long> invoiceIds, RefundOutcome outcome);
}
