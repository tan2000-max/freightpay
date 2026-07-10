package com.freightpay.payment.domain.entity;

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
@Table(name = "payment", schema = "payment_schema")
@Data
public class Payment {

  @Id private Long id;

  @TenantId
  @Column(name = "tenant_id", nullable = false, updatable = false)
  private Long tenantId;

  @Column(nullable = false, length = 80, updatable = false)
  private String provider;

  @Column(name = "provider_payment_id", nullable = false, length = 160, updatable = false)
  private String providerPaymentId;

  @Column(name = "payload_fingerprint", nullable = false, length = 64, updatable = false)
  private String payloadFingerprint;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, updatable = false)
  private PaymentOutcome outcome;

  @Enumerated(EnumType.STRING)
  @Column(name = "rejection_code", updatable = false)
  private PaymentRejectionCode rejectionCode;

  @Column(name = "rejection_detail", length = 500, updatable = false)
  private String rejectionDetail;

  @Column(name = "invoice_id", nullable = false, updatable = false)
  private Long invoiceId;

  @Column(name = "source_account_id", nullable = false, updatable = false)
  private Long sourceAccountId;

  @Column(name = "source_amount_minor", nullable = false, updatable = false)
  private long sourceAmountMinor;

  @Enumerated(EnumType.STRING)
  @Column(name = "source_currency", nullable = false, updatable = false)
  private Currency sourceCurrency;

  @Column(name = "applied_invoice_amount_minor", updatable = false)
  private Long appliedInvoiceAmountMinor;

  @Enumerated(EnumType.STRING)
  @Column(name = "invoice_currency", nullable = false, updatable = false)
  private Currency invoiceCurrency;

  @Column(name = "base_amount_minor", updatable = false)
  private Long baseAmountMinor;

  @Enumerated(EnumType.STRING)
  @Column(name = "base_currency", nullable = false, updatable = false)
  private Currency baseCurrency;

  @Column(name = "rate_version_id", updatable = false)
  private Long rateVersionId;

  @Column(name = "rate_value", precision = 19, scale = 12, updatable = false)
  private BigDecimal rateValue;

  @Column(name = "journal_id", updatable = false)
  private Long journalId;

  @Column(name = "invoice_outstanding_minor", nullable = false, updatable = false)
  private long invoiceOutstandingMinor;

  @Column(name = "available_settlement_minor", nullable = false, updatable = false)
  private long availableSettlementMinor;

  @Column(name = "correlation_id", nullable = false, updatable = false)
  private Long correlationId;

  @Column(name = "occurred_at", nullable = false, updatable = false)
  private Instant occurredAt;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;
}
