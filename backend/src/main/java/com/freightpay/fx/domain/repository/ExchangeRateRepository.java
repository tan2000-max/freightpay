package com.freightpay.fx.domain.repository;

import com.freightpay.common.repository.FreightPayRepository;
import com.freightpay.fx.domain.entity.ExchangeRate;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;

public interface ExchangeRateRepository extends FreightPayRepository<ExchangeRate, Long> {

  Optional<ExchangeRate> findFirstByEffectiveDateLessThanEqualOrderByEffectiveDateDesc(
      LocalDate effectiveDate);

  Optional<ExchangeRate> findFirstByOrderByEffectiveDateDesc();

  boolean existsByEffectiveDate(LocalDate effectiveDate);

  List<ExchangeRate> findByOrderByIdDesc(Pageable pageable);

  List<ExchangeRate> findByIdLessThanOrderByIdDesc(Long id, Pageable pageable);
}
