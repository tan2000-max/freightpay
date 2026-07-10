package com.freightpay.payment.domain.service;

import lombok.Value;

@Value
public class RefundCoverage {
  long settlementMinor;
  long invoiceMinor;
  long baseMinor;
}
