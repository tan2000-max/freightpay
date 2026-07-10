package com.freightpay.dashboard.domain.dto;

import com.freightpay.common.money.Currency;
import lombok.Value;

@Value
public class CurrencyExposure {
  Currency currency;
  long outstandingMinor;
}
