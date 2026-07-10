package com.freightpay.ledger.domain.entity;

import com.freightpay.common.money.Currency;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import lombok.Data;
import org.hibernate.annotations.TenantId;

@Entity
@Table(name = "journal", schema = "ledger_schema")
@Data
public class Journal {

  @Id private Long id;

  @TenantId
  @Column(name = "tenant_id", nullable = false, updatable = false)
  private Long tenantId;

  @Enumerated(EnumType.STRING)
  @Column(name = "journal_type", nullable = false, updatable = false)
  private JournalType journalType;

  @Column(name = "business_reference", nullable = false, length = 160, updatable = false)
  private String businessReference;

  @Column(name = "client_reference", length = 160, updatable = false)
  private String clientReference;

  @Column(name = "payload_fingerprint", length = 64, updatable = false)
  private String payloadFingerprint;

  @Column(name = "effective_date", nullable = false, updatable = false)
  private LocalDate effectiveDate;

  @Column(length = 500, updatable = false)
  private String description;

  @Enumerated(EnumType.STRING)
  @Column(name = "base_currency", nullable = false, updatable = false)
  private Currency baseCurrency;

  @Column(name = "correlation_id", nullable = false, updatable = false)
  private Long correlationId;

  @Column(name = "created_by", updatable = false)
  private Long createdBy;

  @Column(name = "posted_at", nullable = false, updatable = false)
  private Instant postedAt;
}
