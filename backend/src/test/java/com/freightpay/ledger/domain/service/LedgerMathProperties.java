package com.freightpay.ledger.domain.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.freightpay.account.domain.entity.AccountType;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.LongRange;

class LedgerMathProperties {

  @Property(tries = 1_000)
  void debitNormalAccountsUseDebitMinusCredit(
      @ForAll @LongRange(min = 0, max = 1_000_000_000) long debits,
      @ForAll @LongRange(min = 0, max = 1_000_000_000) long credits) {
    assertThat(LedgerMath.normalBalance(AccountType.ASSET, debits, credits))
        .isEqualTo(debits - credits);
    assertThat(LedgerMath.normalBalance(AccountType.EXPENSE, debits, credits))
        .isEqualTo(debits - credits);
  }

  @Property(tries = 1_000)
  void creditNormalAccountsUseCreditMinusDebit(
      @ForAll @LongRange(min = 0, max = 1_000_000_000) long debits,
      @ForAll @LongRange(min = 0, max = 1_000_000_000) long credits) {
    for (AccountType accountType :
        new AccountType[] {AccountType.LIABILITY, AccountType.REVENUE, AccountType.EQUITY}) {
      assertThat(LedgerMath.normalBalance(accountType, debits, credits))
          .isEqualTo(credits - debits);
    }
  }
}
