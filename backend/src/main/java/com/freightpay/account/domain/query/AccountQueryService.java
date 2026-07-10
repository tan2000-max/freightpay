package com.freightpay.account.domain.query;

import com.freightpay.account.domain.entity.Account;
import com.freightpay.account.domain.exception.AccountNotFoundException;
import com.freightpay.account.domain.repository.AccountRepository;
import com.freightpay.common.pagination.CursorCodec;
import com.freightpay.common.pagination.CursorConnection;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class AccountQueryService {

  private static final int DEFAULT_PAGE_SIZE = 25;
  private static final int MAX_PAGE_SIZE = 100;

  private final AccountRepository accountRepository;

  @Transactional(readOnly = true)
  public Account find(UUID accountId) {
    return accountRepository
        .findById(accountId)
        .orElseThrow(() -> new AccountNotFoundException(accountId));
  }

  @Transactional(readOnly = true)
  public CursorConnection<Account> list(Integer first, String after, Boolean active) {
    int requestedSize = first == null ? DEFAULT_PAGE_SIZE : first;
    if (requestedSize < 1 || requestedSize > MAX_PAGE_SIZE) {
      throw new IllegalArgumentException("Page size must be between 1 and 100");
    }
    UUID afterId = after == null ? null : CursorCodec.decode(after);
    PageRequest pageRequest = PageRequest.of(0, requestedSize + 1);
    List<Account> accounts;
    if (active == null) {
      accounts =
          afterId == null
              ? accountRepository.findByOrderByIdAsc(pageRequest)
              : accountRepository.findByIdGreaterThanOrderByIdAsc(afterId, pageRequest);
    } else {
      accounts =
          afterId == null
              ? accountRepository.findByActiveOrderByIdAsc(active, pageRequest)
              : accountRepository.findByActiveAndIdGreaterThanOrderByIdAsc(
                  active, afterId, pageRequest);
    }
    return CursorConnection.from(accounts, requestedSize, Account::getId);
  }
}
