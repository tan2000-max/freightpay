package com.freightpay.fx.domain.command;

import com.freightpay.audit.domain.command.RecordAuditEventCommand;
import com.freightpay.audit.domain.command.RecordAuditEventCommand.RecordAuditEventCommandData;
import com.freightpay.common.idgen.IdGenerator;
import com.freightpay.common.money.Currency;
import com.freightpay.common.multitenant.TenantContext;
import com.freightpay.common.multitenant.TenantContextThreadLocal;
import com.freightpay.fx.domain.entity.ExchangeRate;
import com.freightpay.fx.domain.exception.BackdatedExchangeRateException;
import com.freightpay.fx.domain.exception.ExchangeRateConflictException;
import com.freightpay.fx.domain.repository.ExchangeRateRepository;
import com.freightpay.identity.domain.exception.ForbiddenException;
import com.freightpay.identity.domain.repository.TenantRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import lombok.Builder;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class CreateExchangeRateCommand {

  private final ExchangeRateRepository exchangeRateRepository;
  private final IdGenerator<Long> idGenerator;
  private final TenantRepository tenantRepository;
  private final RecordAuditEventCommand recordAuditEventCommand;
  private final Clock clock;

  @Transactional
  public ExchangeRate execute(CreateExchangeRateCommandData data) {
    TenantContext tenantContext = TenantContextThreadLocal.requireTenantContext();
    if (!tenantContext.getRoles().contains("AP_ADMIN")) {
      throw new ForbiddenException("Only AP Admin may create exchange-rate versions");
    }
    if (data == null || data.getRate() == null || data.getEffectiveDate() == null) {
      throw new IllegalArgumentException("Rate and effective date are required");
    }

    BigDecimal canonicalRate;
    try {
      canonicalRate = data.getRate().setScale(12, RoundingMode.UNNECESSARY);
    } catch (ArithmeticException exception) {
      throw new IllegalArgumentException("Rate supports at most 12 decimal places", exception);
    }
    if (canonicalRate.signum() <= 0 || canonicalRate.precision() > 19) {
      throw new IllegalArgumentException("Rate must be positive and fit DECIMAL(19,12)");
    }

    var tenant =
        tenantRepository
            .findById(tenantContext.getTenantId())
            .filter(value -> value.isActive())
            .orElseThrow(() -> new ForbiddenException("Tenant is not active"));
    LocalDate tenantToday = LocalDate.now(clock.withZone(ZoneId.of(tenant.getTimeZone())));
    if (data.getEffectiveDate().isBefore(tenantToday)) {
      throw new BackdatedExchangeRateException();
    }
    if (exchangeRateRepository.existsByEffectiveDate(data.getEffectiveDate())) {
      throw new ExchangeRateConflictException(
          "An exchange-rate version already exists for this date");
    }
    exchangeRateRepository
        .findFirstByOrderByEffectiveDateDesc()
        .filter(latest -> !data.getEffectiveDate().isAfter(latest.getEffectiveDate()))
        .ifPresent(
            latest -> {
              throw new BackdatedExchangeRateException();
            });

    ExchangeRate rate = new ExchangeRate();
    rate.setId(idGenerator.newId());
    rate.setBaseCurrency(Currency.USD);
    rate.setQuoteCurrency(Currency.CAD);
    rate.setRate(canonicalRate);
    rate.setEffectiveDate(data.getEffectiveDate());
    rate.setCreatedAt(Instant.now(clock));
    rate.setCreatedBy(tenantContext.getUserId());
    rate.setCorrelationId(idGenerator.newId());
    ExchangeRate saved = exchangeRateRepository.save(rate);

    recordAuditEventCommand.execute(
        RecordAuditEventCommandData.builder()
            .action("EXCHANGE_RATE_CREATED")
            .targetType("ExchangeRate")
            .targetId(saved.getId())
            .metadata(
                Map.of(
                    "effectiveDate", saved.getEffectiveDate().toString(),
                    "rate", saved.getRate().toPlainString()))
            .build());
    return saved;
  }

  @Builder
  @Data
  public static class CreateExchangeRateCommandData {
    private BigDecimal rate;
    private LocalDate effectiveDate;
  }
}
