package com.freightpay.fx.domain.repository;

import com.freightpay.common.repository.FreightPayRepository;
import com.freightpay.fx.domain.entity.ExchangeRate;
import java.time.LocalDate;
import java.util.Optional;

public interface ExchangeRateRepository extends FreightPayRepository<ExchangeRate, Long> {

  Optional<ExchangeRate> findFirstByEffectiveDateLessThanEqualOrderByEffectiveDateDesc(
      LocalDate effectiveDate);

  Optional<ExchangeRate> findFirstByOrderByEffectiveDateDesc();

  boolean existsByEffectiveDate(LocalDate effectiveDate);
}
