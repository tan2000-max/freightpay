package com.freightpay.fx.domain.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.freightpay.common.money.Currency;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class FxServiceTest {

  private final FxService fxService = new FxService(null);

  @Test
  void convertsBothCanonicalDirectionsWithoutFloatingPoint() {
    ExchangeRateSnapshot snapshot = snapshot("1.350000000000");

    assertThat(fxService.convert(10_000, Currency.USD, Currency.CAD, snapshot)).isEqualTo(13_500);
    assertThat(fxService.convert(13_500, Currency.CAD, Currency.USD, snapshot)).isEqualTo(10_000);
    assertThat(fxService.convert(10_000, Currency.USD, Currency.USD, snapshot)).isEqualTo(10_000);
  }

  @Test
  void conversionUsesHalfEvenAtTheSingleRoundingBoundary() {
    ExchangeRateSnapshot snapshot = snapshot("1.500000000000");

    assertThat(fxService.convert(1, Currency.USD, Currency.CAD, snapshot)).isEqualTo(2);
    assertThat(fxService.convert(3, Currency.USD, Currency.CAD, snapshot)).isEqualTo(4);
  }

  @Test
  void requiredPositiveConversionRejectsZeroEffectAndOverflow() {
    assertThatThrownBy(
            () ->
                fxService.convertRequiredPositive(
                    1, Currency.CAD, Currency.USD, snapshot("1000.000000000000")))
        .isInstanceOf(ArithmeticException.class)
        .hasMessage("Converted amount is below one minor unit");

    assertThatThrownBy(
            () ->
                fxService.convert(
                    Long.MAX_VALUE, Currency.USD, Currency.CAD, snapshot("2.000000000000")))
        .isInstanceOf(ArithmeticException.class);
  }

  private ExchangeRateSnapshot snapshot(String rate) {
    return ExchangeRateSnapshot.builder()
        .rateId(UUID.fromString("70000000-0000-0000-0000-000000000007"))
        .rate(new BigDecimal(rate))
        .effectiveDate(LocalDate.of(2026, 7, 10))
        .build();
  }
}
