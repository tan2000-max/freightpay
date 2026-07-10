package com.freightpay.invoice.domain.service;

import java.math.BigDecimal;
import lombok.Builder;
import lombok.Value;

@Builder
@Value
public class InvoiceLineDetails {
  String description;
  BigDecimal quantity;
  long unitPriceMinor;
  Long expenseAccountId;
}
