package com.freightpay.dashboard.domain.dto;

import com.freightpay.common.money.Currency;
import java.util.List;
import lombok.Builder;
import lombok.Value;

@Builder
@Value
public class DashboardSummary {
  long openInvoiceCount;
  long overdueInvoiceCount;
  long dueSoonInvoiceCount;
  long outstandingBaseMinor;
  Currency baseCurrency;
  long appliedPaymentCount;
  long appliedRefundCount;
  List<CurrencyExposure> exposures;
  List<PriorityInvoice> priorityInvoices;
}
