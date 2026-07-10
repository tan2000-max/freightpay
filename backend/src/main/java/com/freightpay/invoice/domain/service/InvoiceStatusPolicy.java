package com.freightpay.invoice.domain.service;

import com.freightpay.invoice.domain.entity.InvoiceState;
import com.freightpay.invoice.domain.entity.InvoiceViewStatus;
import java.time.LocalDate;

public final class InvoiceStatusPolicy {

  private InvoiceStatusPolicy() {}

  public static InvoiceViewStatus viewStatus(
      InvoiceState state, LocalDate dueDate, LocalDate tenantToday) {
    if (state == InvoiceState.SENT && dueDate.isBefore(tenantToday)) {
      return InvoiceViewStatus.OVERDUE;
    }
    return InvoiceViewStatus.valueOf(state.name());
  }
}
