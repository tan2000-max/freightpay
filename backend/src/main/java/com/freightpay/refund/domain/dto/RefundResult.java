package com.freightpay.refund.domain.dto;

import com.freightpay.refund.domain.entity.Refund;
import lombok.Value;

@Value
public class RefundResult {
  Refund refund;
  boolean replayed;

  public long getInvoiceOutstandingMinor() {
    return refund.getInvoiceOutstandingMinor();
  }
}
