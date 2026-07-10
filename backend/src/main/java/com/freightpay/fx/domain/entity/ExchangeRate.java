package com.freightpay.fx.domain.entity;

import com.freightpay.common.money.Currency;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import lombok.Data;
import org.hibernate.annotations.TenantId;

@Entity
@Table(name = "exchange_rate", schema = "fx_schema")
@Data
public class ExchangeRate {

  @Id private UUID id;

  @TenantId
  @Column(name = "tenant_id", nullable = false, updatable = false)
  private UUID tenantId;

  @Enumerated(EnumType.STRING)
  @Column(name = "base_currency", nullable = false, updatable = false)
  private Currency baseCurrency;

  @Enumerated(EnumType.STRING)
  @Column(name = "quote_currency", nullable = false, updatable = false)
  private Currency quoteCurrency;

  @Column(nullable = false, precision = 19, scale = 12, updatable = false)
  private BigDecimal rate;

  @Column(name = "effective_date", nullable = false, updatable = false)
  private LocalDate effectiveDate;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "created_by", updatable = false)
  private UUID createdBy;

  @Column(name = "correlation_id", nullable = false, updatable = false)
  private UUID correlationId;
}
