package com.freightpay.ledger.domain.query;

import com.freightpay.account.domain.entity.Account;
import com.freightpay.account.domain.exception.AccountNotFoundException;
import com.freightpay.account.domain.repository.AccountRepository;
import com.freightpay.common.money.Currency;
import com.freightpay.common.multitenant.TenantContextThreadLocal;
import com.freightpay.identity.domain.exception.ForbiddenException;
import com.freightpay.identity.domain.repository.TenantRepository;
import com.freightpay.ledger.domain.dto.AccountBalance;
import com.freightpay.ledger.domain.repository.JournalEntryRepository;
import com.freightpay.ledger.domain.repository.JournalEntryTotals;
import com.freightpay.ledger.domain.service.LedgerMath;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class LedgerQueryService {

  private final AccountRepository accountRepository;
  private final JournalEntryRepository journalEntryRepository;
  private final TenantRepository tenantRepository;

  @Transactional(readOnly = true)
  public AccountBalance balance(Long accountId) {
    Account account =
        accountRepository
            .findById(accountId)
            .orElseThrow(() -> new AccountNotFoundException(accountId));
    JournalEntryTotals totals = journalEntryRepository.aggregateByAccountId(accountId);
    Currency baseCurrency =
        tenantRepository
            .findById(TenantContextThreadLocal.requireTenantContext().getTenantId())
            .filter(tenant -> tenant.isActive())
            .map(tenant -> Currency.valueOf(tenant.getBaseCurrency()))
            .orElseThrow(() -> new ForbiddenException("Tenant is not active"));

    return AccountBalance.builder()
        .accountId(account.getId())
        .nativeCurrency(account.getCurrency())
        .nativeBalanceMinor(
            LedgerMath.normalBalance(
                account.getAccountType(), totals.getNativeDebits(), totals.getNativeCredits()))
        .baseCurrency(baseCurrency)
        .baseBalanceMinor(
            LedgerMath.normalBalance(
                account.getAccountType(), totals.getBaseDebits(), totals.getBaseCredits()))
        .build();
  }
}
