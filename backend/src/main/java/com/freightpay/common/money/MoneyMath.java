package com.freightpay.common.money;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class MoneyMath {

  private MoneyMath() {}

  public static long ratio(long totalMinor, long numerator, long denominator) {
    if (totalMinor < 0 || numerator < 0 || denominator <= 0 || numerator > denominator) {
      throw new IllegalArgumentException("Ratio inputs are outside their valid range");
    }
    return BigDecimal.valueOf(totalMinor)
        .multiply(BigDecimal.valueOf(numerator))
        .divide(BigDecimal.valueOf(denominator), 0, RoundingMode.HALF_EVEN)
        .longValueExact();
  }
}
