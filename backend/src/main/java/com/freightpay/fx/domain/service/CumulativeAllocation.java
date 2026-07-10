package com.freightpay.fx.domain.service;

import com.freightpay.common.money.MoneyMath;
import lombok.Value;

public final class CumulativeAllocation {

  private CumulativeAllocation() {}

  public static Allocation allocate(
      long sourceTotal,
      long invoiceTotal,
      long baseTotal,
      long proposedCumulativeSource,
      long currentInvoiceCoverage,
      long currentBaseCoverage) {
    if (sourceTotal <= 0 || invoiceTotal <= 0 || baseTotal <= 0) {
      throw new IllegalArgumentException("Allocation totals must be positive");
    }
    if (proposedCumulativeSource < 0 || proposedCumulativeSource > sourceTotal) {
      throw new IllegalArgumentException("Cumulative source is outside the source total");
    }
    if (currentInvoiceCoverage < 0
        || currentInvoiceCoverage > invoiceTotal
        || currentBaseCoverage < 0
        || currentBaseCoverage > baseTotal) {
      throw new IllegalArgumentException("Current coverage is outside its total");
    }

    long targetInvoice =
        proposedCumulativeSource == sourceTotal
            ? invoiceTotal
            : MoneyMath.ratio(invoiceTotal, proposedCumulativeSource, sourceTotal);
    long targetBase =
        proposedCumulativeSource == sourceTotal
            ? baseTotal
            : MoneyMath.ratio(baseTotal, proposedCumulativeSource, sourceTotal);
    if (targetInvoice < currentInvoiceCoverage || targetBase < currentBaseCoverage) {
      throw new IllegalArgumentException("Cumulative coverage cannot move backward");
    }
    return new Allocation(
        Math.subtractExact(targetInvoice, currentInvoiceCoverage),
        Math.subtractExact(targetBase, currentBaseCoverage));
  }

  @Value
  public static class Allocation {
    long invoiceMinor;
    long baseMinor;
  }
}
