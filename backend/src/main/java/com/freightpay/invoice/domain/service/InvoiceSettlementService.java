package com.freightpay.invoice.domain.service;

import com.freightpay.invoice.domain.entity.Invoice;
import com.freightpay.invoice.domain.entity.InvoiceState;
import com.freightpay.invoice.domain.exception.InvoiceNotFoundException;
import com.freightpay.invoice.domain.repository.InvoiceRepository;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class InvoiceSettlementService {

  private final InvoiceRepository invoiceRepository;

  @Transactional
  public Invoice lock(Long invoiceId) {
    return invoiceRepository
        .findLockedById(invoiceId)
        .orElseThrow(() -> new InvoiceNotFoundException(invoiceId));
  }

  @Transactional
  public void markPaid(Invoice invoice, Instant changedAt) {
    if (invoice.getState() != InvoiceState.PAID) {
      invoice.setState(InvoiceState.PAID);
      invoice.setUpdatedAt(changedAt);
      invoiceRepository.save(invoice);
    }
  }

  @Transactional
  public void reopen(Invoice invoice, Instant changedAt) {
    if (invoice.getState() == InvoiceState.PAID) {
      invoice.setState(InvoiceState.SENT);
      invoice.setUpdatedAt(changedAt);
      invoiceRepository.save(invoice);
    }
  }
}
