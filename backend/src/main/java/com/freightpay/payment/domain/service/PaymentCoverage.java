package com.freightpay.payment.domain.service;

import lombok.Value;

@Value
public class PaymentCoverage {
  long settlementMinor;
  long invoiceMinor;
  long baseMinor;
}
