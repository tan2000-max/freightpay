package com.freightpay.invoice.domain.service;

import com.freightpay.common.money.Currency;
import java.time.LocalDate;
import java.util.List;
import lombok.Builder;
import lombok.Value;

@Builder
@Value
public class InvoiceDraftDetails {
  Long vendorId;
  String invoiceNumber;
  LocalDate invoiceDate;
  LocalDate dueDate;
  Currency invoiceCurrency;
  Currency settlementCurrency;
  String notes;
  List<InvoiceLineDetails> lines;
}
