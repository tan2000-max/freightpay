package com.freightpay.invoice.domain.repository;

import com.freightpay.common.repository.FreightPayRepository;
import com.freightpay.invoice.domain.entity.InvoiceLine;
import java.util.List;

public interface InvoiceLineRepository extends FreightPayRepository<InvoiceLine, Long> {

  List<InvoiceLine> findByInvoiceIdOrderBySequenceAsc(Long invoiceId);

  void deleteByInvoiceId(Long invoiceId);
}
