package com.freightpay.fx.domain.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;

@Builder
@Value
public class ExchangeRateSnapshot {
  @NonNull UUID rateId;
  @NonNull BigDecimal rate;
  @NonNull LocalDate effectiveDate;
}
