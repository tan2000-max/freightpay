package com.freightpay.refund.domain.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.freightpay.fx.domain.service.CumulativeAllocation;
import java.util.List;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

class RefundAllocationProperties {

  @Property(tries = 1_000)
  void arbitraryPartialRefundsConsumeTheExactOriginalRemainder(
      @ForAll("partitions") List<Long> partition) {
    long cumulativePrincipal = 0;
    long cumulativeInvoice = 0;
    long cumulativeBase = 0;
    for (long part : partition) {
      cumulativePrincipal += part;
      CumulativeAllocation.Allocation allocation =
          CumulativeAllocation.allocate(
              10_000, 13_500, 10_000, cumulativePrincipal, cumulativeInvoice, cumulativeBase);
      cumulativeInvoice += allocation.getInvoiceMinor();
      cumulativeBase += allocation.getBaseMinor();
    }

    assertThat(cumulativePrincipal).isEqualTo(10_000);
    assertThat(cumulativeInvoice).isEqualTo(13_500);
    assertThat(cumulativeBase).isEqualTo(10_000);
  }

  @Provide
  Arbitrary<List<Long>> partitions() {
    return Arbitraries.longs()
        .between(1, 9_998)
        .flatMap(
            first ->
                Arbitraries.longs()
                    .between(1, 9_999 - first)
                    .map(second -> List.of(first, second, 10_000 - first - second)));
  }
}
