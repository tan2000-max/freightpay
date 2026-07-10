package com.freightpay.dashboard.domain.dto;

import com.freightpay.common.money.Currency;
import com.freightpay.invoice.domain.entity.InvoiceViewStatus;
import java.time.LocalDate;
import lombok.Builder;
import lombok.Value;

@Builder
@Value
public class PriorityInvoice {
  Long invoiceId;
  String invoiceNumber;
  String vendorName;
  InvoiceViewStatus status;
  LocalDate dueDate;
  long outstandingMinor;
  Currency currency;
}
