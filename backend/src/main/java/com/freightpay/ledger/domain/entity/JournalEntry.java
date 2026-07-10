package com.freightpay.ledger.domain.entity;

import com.freightpay.common.money.Currency;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.Data;
import org.hibernate.annotations.TenantId;

@Entity
@Table(name = "journal_entry", schema = "ledger_schema")
@Data
public class JournalEntry {

  @Id private Long id;

  @TenantId
  @Column(name = "tenant_id", nullable = false, updatable = false)
  private Long tenantId;

  @Column(name = "journal_id", nullable = false, updatable = false)
  private Long journalId;

  @Column(name = "account_id", nullable = false, updatable = false)
  private Long accountId;

  @Column(nullable = false, updatable = false)
  private int sequence;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, updatable = false)
  private EntrySide side;

  @Column(name = "native_amount_minor", nullable = false, updatable = false)
  private long nativeAmountMinor;

  @Enumerated(EnumType.STRING)
  @Column(name = "native_currency", nullable = false, updatable = false)
  private Currency nativeCurrency;

  @Column(name = "base_amount_minor", nullable = false, updatable = false)
  private long baseAmountMinor;

  @Enumerated(EnumType.STRING)
  @Column(name = "base_currency", nullable = false, updatable = false)
  private Currency baseCurrency;

  @Column(name = "rate_version_id", updatable = false)
  private Long rateVersionId;

  @Column(name = "rate_value", precision = 19, scale = 12, updatable = false)
  private BigDecimal rateValue;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;
}
