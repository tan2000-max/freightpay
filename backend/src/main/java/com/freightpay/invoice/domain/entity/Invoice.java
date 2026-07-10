package com.freightpay.invoice.domain.entity;

import com.freightpay.common.money.Currency;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import lombok.Data;
import org.hibernate.annotations.TenantId;

@Entity
@Table(name = "invoice", schema = "invoice_schema")
@Data
public class Invoice {

  @Id private Long id;

  @TenantId
  @Column(name = "tenant_id", nullable = false, updatable = false)
  private Long tenantId;

  @Column(name = "vendor_id", nullable = false)
  private Long vendorId;

  @Column(name = "invoice_number", nullable = false, length = 100)
  private String invoiceNumber;

  @Column(name = "invoice_number_normalized", nullable = false, length = 100)
  private String invoiceNumberNormalized;

  @Column(name = "invoice_date", nullable = false)
  private LocalDate invoiceDate;

  @Column(name = "due_date", nullable = false)
  private LocalDate dueDate;

  @Enumerated(EnumType.STRING)
  @Column(name = "invoice_currency", nullable = false)
  private Currency invoiceCurrency;

  @Enumerated(EnumType.STRING)
  @Column(name = "settlement_currency", nullable = false)
  private Currency settlementCurrency;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private InvoiceState state;

  @Column(length = 1000)
  private String notes;

  @Column(name = "invoice_total_minor", nullable = false)
  private long invoiceTotalMinor;

  @Column(name = "settlement_total_minor")
  private Long settlementTotalMinor;

  @Column(name = "base_total_minor")
  private Long baseTotalMinor;

  @Column(name = "rate_version_id")
  private Long rateVersionId;

  @Column(name = "rate_value", precision = 19, scale = 12)
  private BigDecimal rateValue;

  @Column(name = "rate_effective_date")
  private LocalDate rateEffectiveDate;

  @Column(name = "vendor_name_snapshot", length = 160)
  private String vendorNameSnapshot;

  @Column(name = "vendor_reference_snapshot", length = 100)
  private String vendorReferenceSnapshot;

  @Column(name = "vendor_email_snapshot", length = 320)
  private String vendorEmailSnapshot;

  @Column(name = "ap_account_id")
  private Long apAccountId;

  @Column(name = "journal_id")
  private Long journalId;

  @Column(name = "sent_at")
  private Instant sentAt;

  @Column(name = "sent_by")
  private Long sentBy;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  @Version private long version;
}
