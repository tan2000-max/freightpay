package com.freightpay.account.domain.repository;

import com.freightpay.account.domain.entity.Account;
import com.freightpay.account.domain.entity.AccountPurpose;
import com.freightpay.common.money.Currency;
import com.freightpay.common.repository.FreightPayRepository;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;

public interface AccountRepository extends FreightPayRepository<Account, Long> {

  boolean existsByCode(String code);

  boolean existsByPurposeAndCurrencyAndActiveTrue(AccountPurpose purpose, Currency currency);

  Optional<Account> findByPurposeAndCurrencyAndActiveTrue(
      AccountPurpose purpose, Currency currency);

  List<Account> findByOrderByIdAsc(Pageable pageable);

  List<Account> findByIdGreaterThanOrderByIdAsc(Long id, Pageable pageable);

  List<Account> findByActiveOrderByIdAsc(boolean active, Pageable pageable);

  List<Account> findByActiveAndIdGreaterThanOrderByIdAsc(
      boolean active, Long id, Pageable pageable);
}
