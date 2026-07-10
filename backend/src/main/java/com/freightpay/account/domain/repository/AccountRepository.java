package com.freightpay.account.domain.repository;

import com.freightpay.account.domain.entity.Account;
import com.freightpay.account.domain.entity.AccountPurpose;
import com.freightpay.common.money.Currency;
import com.freightpay.common.repository.FreightPayRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;

public interface AccountRepository extends FreightPayRepository<Account, UUID> {

  boolean existsByCode(String code);

  boolean existsByPurposeAndCurrencyAndActiveTrue(AccountPurpose purpose, Currency currency);

  List<Account> findByOrderByIdAsc(Pageable pageable);

  List<Account> findByIdGreaterThanOrderByIdAsc(UUID id, Pageable pageable);

  List<Account> findByActiveOrderByIdAsc(boolean active, Pageable pageable);

  List<Account> findByActiveAndIdGreaterThanOrderByIdAsc(
      boolean active, UUID id, Pageable pageable);
}
