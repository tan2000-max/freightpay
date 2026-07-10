package com.freightpay.ledger.domain.dto;

import com.freightpay.common.money.Currency;
import lombok.Builder;
import lombok.Value;

@Builder
@Value
public class AccountBalance {
  Long accountId;
  Currency nativeCurrency;
  long nativeBalanceMinor;
  Currency baseCurrency;
  long baseBalanceMinor;
}
