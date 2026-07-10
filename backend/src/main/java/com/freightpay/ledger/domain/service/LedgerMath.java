package com.freightpay.ledger.domain.service;

import com.freightpay.account.domain.entity.AccountType;

public final class LedgerMath {

  private LedgerMath() {}

  public static long normalBalance(AccountType accountType, long debits, long credits) {
    return switch (accountType) {
      case ASSET, EXPENSE -> Math.subtractExact(debits, credits);
      case LIABILITY, REVENUE, EQUITY -> Math.subtractExact(credits, debits);
    };
  }
}
