package com.freightpay.fx.domain.repository;

import com.freightpay.common.repository.FreightPayRepository;
import com.freightpay.fx.domain.entity.ExchangeRate;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

public interface ExchangeRateRepository extends FreightPayRepository<ExchangeRate, UUID> {

  Optional<ExchangeRate> findFirstByEffectiveDateLessThanEqualOrderByEffectiveDateDesc(
      LocalDate effectiveDate);

  Optional<ExchangeRate> findFirstByOrderByEffectiveDateDesc();

  boolean existsByEffectiveDate(LocalDate effectiveDate);
}
