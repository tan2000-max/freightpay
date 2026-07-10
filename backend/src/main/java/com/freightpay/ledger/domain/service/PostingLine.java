package com.freightpay.ledger.domain.service;

import com.freightpay.common.money.Currency;
import com.freightpay.ledger.domain.entity.EntrySide;
import java.math.BigDecimal;
import lombok.Builder;
import lombok.Value;

@Builder
@Value
public class PostingLine {
  Long accountId;
  EntrySide side;
  long nativeAmountMinor;
  Currency nativeCurrency;
  long baseAmountMinor;
  Currency baseCurrency;
  Long rateVersionId;
  BigDecimal rateValue;
}
