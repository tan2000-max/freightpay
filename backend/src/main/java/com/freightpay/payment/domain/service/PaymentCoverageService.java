package com.freightpay.payment.domain.service;

import com.freightpay.payment.domain.entity.PaymentApplication;
import com.freightpay.payment.domain.repository.PaymentApplicationRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class PaymentCoverageService {

  private final PaymentApplicationRepository paymentApplicationRepository;

  @Transactional(readOnly = true)
  public PaymentCoverage forInvoice(Long invoiceId) {
    List<PaymentApplication> applications =
        paymentApplicationRepository.findByInvoiceIdOrderByCreatedAtAsc(invoiceId);
    long settlement = 0;
    long invoice = 0;
    long base = 0;
    for (PaymentApplication application : applications) {
      settlement = Math.addExact(settlement, application.getSettlementAmountMinor());
      invoice = Math.addExact(invoice, application.getInvoiceAmountMinor());
      base = Math.addExact(base, application.getBaseAmountMinor());
    }
    return new PaymentCoverage(settlement, invoice, base);
  }
}
