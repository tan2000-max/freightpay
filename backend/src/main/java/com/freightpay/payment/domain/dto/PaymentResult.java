package com.freightpay.payment.domain.dto;

import com.freightpay.payment.domain.entity.Payment;
import lombok.Value;

@Value
public class PaymentResult {
  Payment payment;
  boolean replayed;

  public long getOutstandingInvoiceMinor() {
    return payment.getInvoiceOutstandingMinor();
  }
}
