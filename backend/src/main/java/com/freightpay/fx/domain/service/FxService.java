package com.freightpay.fx.domain.service;

import com.freightpay.common.money.Currency;
import com.freightpay.fx.domain.entity.ExchangeRate;
import com.freightpay.fx.domain.exception.RateNotFoundException;
import com.freightpay.fx.domain.repository.ExchangeRateRepository;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class FxService {

  private static final MathContext INTERMEDIATE_PRECISION = MathContext.DECIMAL128;

  private final ExchangeRateRepository exchangeRateRepository;

  @Transactional(readOnly = true)
  public ExchangeRateSnapshot snapshotFor(LocalDate tenantLocalDate) {
    ExchangeRate rate =
        exchangeRateRepository
            .findFirstByEffectiveDateLessThanEqualOrderByEffectiveDateDesc(tenantLocalDate)
            .orElseThrow(() -> new RateNotFoundException(tenantLocalDate));
    return ExchangeRateSnapshot.builder()
        .rateId(rate.getId())
        .rate(rate.getRate())
        .effectiveDate(rate.getEffectiveDate())
        .build();
  }

  public long convert(
      long amountMinor,
      Currency sourceCurrency,
      Currency targetCurrency,
      ExchangeRateSnapshot snapshot) {
    if (sourceCurrency == targetCurrency) {
      return amountMinor;
    }
    BigDecimal amount = BigDecimal.valueOf(amountMinor);
    BigDecimal converted =
        sourceCurrency == Currency.USD && targetCurrency == Currency.CAD
            ? amount.multiply(snapshot.getRate(), INTERMEDIATE_PRECISION)
            : amount.divide(snapshot.getRate(), INTERMEDIATE_PRECISION);
    return converted.setScale(0, RoundingMode.HALF_EVEN).longValueExact();
  }

  public long convertRequiredPositive(
      long amountMinor,
      Currency sourceCurrency,
      Currency targetCurrency,
      ExchangeRateSnapshot snapshot) {
    if (amountMinor <= 0) {
      throw new IllegalArgumentException("Amount must be positive");
    }
    long converted = convert(amountMinor, sourceCurrency, targetCurrency, snapshot);
    if (converted < 1) {
      throw new ArithmeticException("Converted amount is below one minor unit");
    }
    return converted;
  }
}
