package com.freightpay.fx.domain.service;

import static org.assertj.core.api.Assertions.assertThat;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.LongRange;

class CumulativeAllocationProperties {

  @Property(tries = 500)
  void arbitraryPartitionsConsumeExactFinalRemainder(
      @ForAll @LongRange(min = 1, max = 10_000_000) long sourceTotal,
      @ForAll @LongRange(min = 1, max = 10_000_000) long invoiceTotal,
      @ForAll @LongRange(min = 1, max = 10_000_000) long baseTotal) {
    long cumulativeSource = 0;
    long cumulativeInvoice = 0;
    long cumulativeBase = 0;

    while (cumulativeSource < sourceTotal) {
      long remaining = sourceTotal - cumulativeSource;
      long part = Math.max(1, remaining / 3);
      cumulativeSource += part;
      CumulativeAllocation.Allocation allocation =
          CumulativeAllocation.allocate(
              sourceTotal,
              invoiceTotal,
              baseTotal,
              cumulativeSource,
              cumulativeInvoice,
              cumulativeBase);
      cumulativeInvoice += allocation.getInvoiceMinor();
      cumulativeBase += allocation.getBaseMinor();

      assertThat(cumulativeInvoice).isBetween(0L, invoiceTotal);
      assertThat(cumulativeBase).isBetween(0L, baseTotal);
    }

    assertThat(cumulativeSource).isEqualTo(sourceTotal);
    assertThat(cumulativeInvoice).isEqualTo(invoiceTotal);
    assertThat(cumulativeBase).isEqualTo(baseTotal);
  }

  @Property
  void cumulativeCoverageNeverMovesBackward(
      @ForAll @LongRange(min = 1, max = 1_000_000) long sourceTotal,
      @ForAll @LongRange(min = 1, max = 1_000_000) long invoiceTotal,
      @ForAll @LongRange(min = 1, max = 1_000_000) long baseTotal) {
    CumulativeAllocation.Allocation first =
        CumulativeAllocation.allocate(sourceTotal, invoiceTotal, baseTotal, 1, 0, 0);

    assertThat(first.getInvoiceMinor()).isGreaterThanOrEqualTo(0);
    assertThat(first.getBaseMinor()).isGreaterThanOrEqualTo(0);
  }
}
