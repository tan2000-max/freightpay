package com.freightpay.account.domain.service;

import com.freightpay.account.domain.entity.Account;
import com.freightpay.account.domain.exception.AccountNotFoundException;
import com.freightpay.account.domain.exception.AccountNotPostableException;
import com.freightpay.account.domain.repository.AccountRepository;
import com.freightpay.common.money.Currency;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class AccountService {

  private final AccountRepository accountRepository;

  @Transactional(readOnly = true)
  public Account requirePostable(UUID accountId, Currency expectedCurrency) {
    Account account =
        accountRepository
            .findById(accountId)
            .orElseThrow(() -> new AccountNotFoundException(accountId));
    if (!account.isActive()) {
      throw new AccountNotPostableException("Archived account cannot receive new entries");
    }
    if (account.getCurrency() != expectedCurrency) {
      throw new AccountNotPostableException("Account currency does not match the posting currency");
    }
    return account;
  }
}
