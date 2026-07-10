package com.freightpay.account.domain.service;

import com.freightpay.account.domain.entity.Account;
import com.freightpay.account.domain.entity.AccountPurpose;
import com.freightpay.account.domain.entity.AccountType;
import com.freightpay.account.domain.exception.AccountNotFoundException;
import com.freightpay.account.domain.exception.AccountNotPostableException;
import com.freightpay.account.domain.repository.AccountRepository;
import com.freightpay.common.money.Currency;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class AccountService {

  private final AccountRepository accountRepository;

  @Transactional(readOnly = true)
  public Account requireExistingCurrency(Long accountId, Currency expectedCurrency) {
    Account account =
        accountRepository
            .findById(accountId)
            .orElseThrow(() -> new AccountNotFoundException(accountId));
    if (account.getCurrency() != expectedCurrency) {
      throw new AccountNotPostableException("Account currency does not match the posting currency");
    }
    return account;
  }

  @Transactional(readOnly = true)
  public Account requirePostable(Long accountId, Currency expectedCurrency) {
    Account account = requireExistingCurrency(accountId, expectedCurrency);
    if (!account.isActive()) {
      throw new AccountNotPostableException("Archived account cannot receive new entries");
    }
    return account;
  }

  @Transactional(readOnly = true)
  public Account requireExpense(Long accountId, Currency expectedCurrency) {
    Account account = requirePostable(accountId, expectedCurrency);
    if (account.getAccountType() != AccountType.EXPENSE) {
      throw new AccountNotPostableException("Invoice lines require an Expense account");
    }
    return account;
  }

  @Transactional(readOnly = true)
  public Account requireAsset(Long accountId, Currency expectedCurrency) {
    Account account = requirePostable(accountId, expectedCurrency);
    if (account.getAccountType() != AccountType.ASSET) {
      throw new AccountNotPostableException("Payment source requires an Asset account");
    }
    return account;
  }

  @Transactional(readOnly = true)
  public Account requireAccountsPayable(Currency currency) {
    return accountRepository
        .findByPurposeAndCurrencyAndActiveTrue(AccountPurpose.ACCOUNTS_PAYABLE, currency)
        .orElseThrow(
            () ->
                new AccountNotPostableException(
                    "No active Accounts Payable account exists for " + currency));
  }
}
