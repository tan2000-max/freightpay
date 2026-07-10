package com.freightpay.payment.domain.repository;

import com.freightpay.common.repository.FreightPayRepository;
import com.freightpay.payment.domain.entity.PaymentApplication;
import java.util.List;

public interface PaymentApplicationRepository
    extends FreightPayRepository<PaymentApplication, Long> {

  List<PaymentApplication> findByInvoiceIdOrderByCreatedAtAsc(Long invoiceId);

  List<PaymentApplication> findByInvoiceIdInOrderByCreatedAtAsc(List<Long> invoiceIds);

  List<PaymentApplication> findByPaymentIdOrderByCreatedAtAsc(Long paymentId);
}
