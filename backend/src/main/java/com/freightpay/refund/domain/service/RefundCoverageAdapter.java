package com.freightpay.refund.domain.service;

import com.freightpay.payment.domain.service.RefundCoverage;
import com.freightpay.payment.domain.service.RefundCoveragePort;
import com.freightpay.refund.domain.entity.Refund;
import com.freightpay.refund.domain.entity.RefundOutcome;
import com.freightpay.refund.domain.repository.RefundRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class RefundCoverageAdapter implements RefundCoveragePort {

  private final RefundRepository refundRepository;

  @Override
  @Transactional(readOnly = true)
  public RefundCoverage forInvoice(Long invoiceId) {
    List<Refund> refunds =
        refundRepository.findByInvoiceIdAndOutcomeOrderByCreatedAtAsc(
            invoiceId, RefundOutcome.APPLIED);
    long settlement = 0;
    long invoice = 0;
    long base = 0;
    for (Refund refund : refunds) {
      settlement = Math.addExact(settlement, refund.getPaymentAmountMinor());
      invoice = Math.addExact(invoice, refund.getInvoiceAmountMinor());
      base = Math.addExact(base, refund.getBaseAmountMinor());
    }
    return new RefundCoverage(settlement, invoice, base);
  }
}
