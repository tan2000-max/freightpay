package com.freightpay.invoice.domain.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class InvoiceLineCalculator {

  private InvoiceLineCalculator() {}

  public static long totalMinor(BigDecimal quantity, long unitPriceMinor) {
    if (quantity == null || quantity.signum() <= 0 || quantity.scale() > 4 || unitPriceMinor <= 0) {
      throw new IllegalArgumentException(
          "Line quantity must be positive with at most four decimals and price must be positive");
    }
    long total =
        quantity
            .multiply(BigDecimal.valueOf(unitPriceMinor))
            .setScale(0, RoundingMode.HALF_EVEN)
            .longValueExact();
    if (total < 1) {
      throw new IllegalArgumentException("Invoice line total must be at least one minor unit");
    }
    return total;
  }
}
