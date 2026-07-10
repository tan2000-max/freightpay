package com.freightpay.invoice.domain.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.freightpay.invoice.domain.entity.InvoiceState;
import com.freightpay.invoice.domain.entity.InvoiceViewStatus;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class InvoiceStatusPolicyTest {

  @Test
  void sentBecomesOverdueOnlyAfterItsDueDate() {
    assertThat(
            InvoiceStatusPolicy.viewStatus(
                InvoiceState.SENT, LocalDate.of(2026, 7, 10), LocalDate.of(2026, 7, 10)))
        .isEqualTo(InvoiceViewStatus.SENT);
    assertThat(
            InvoiceStatusPolicy.viewStatus(
                InvoiceState.SENT, LocalDate.of(2026, 7, 10), LocalDate.of(2026, 7, 11)))
        .isEqualTo(InvoiceViewStatus.OVERDUE);
    assertThat(
            InvoiceStatusPolicy.viewStatus(
                InvoiceState.PAID, LocalDate.of(2026, 7, 10), LocalDate.of(2026, 7, 11)))
        .isEqualTo(InvoiceViewStatus.PAID);
  }
}
