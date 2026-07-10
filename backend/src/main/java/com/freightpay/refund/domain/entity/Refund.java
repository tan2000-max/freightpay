package com.freightpay.refund.domain.entity;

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
@Table(name = "refund", schema = "refund_schema")
@Data
public class Refund {

  @Id private Long id;

  @TenantId
  @Column(name = "tenant_id", nullable = false, updatable = false)
  private Long tenantId;

  @Column(name = "payment_id", nullable = false, updatable = false)
  private Long paymentId;

  @Column(name = "invoice_id", nullable = false, updatable = false)
  private Long invoiceId;

  @Column(nullable = false, length = 80, updatable = false)
  private String provider;

  @Column(name = "provider_refund_id", nullable = false, length = 160, updatable = false)
  private String providerRefundId;

  @Column(name = "payload_fingerprint", nullable = false, length = 64, updatable = false)
  private String payloadFingerprint;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, updatable = false)
  private RefundOutcome outcome;

  @Enumerated(EnumType.STRING)
  @Column(name = "rejection_code", updatable = false)
  private RefundRejectionCode rejectionCode;

  @Column(name = "payment_amount_minor", nullable = false, updatable = false)
  private long paymentAmountMinor;

  @Enumerated(EnumType.STRING)
  @Column(name = "payment_currency", nullable = false, updatable = false)
  private Currency paymentCurrency;

  @Column(name = "invoice_amount_minor", updatable = false)
  private Long invoiceAmountMinor;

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

  @Column(name = "original_payment_journal_id", nullable = false, updatable = false)
  private Long originalPaymentJournalId;

  @Column(name = "journal_id", updatable = false)
  private Long journalId;

  @Column(nullable = false, length = 500, updatable = false)
  private String reason;

  @Column(name = "invoice_outstanding_minor", nullable = false, updatable = false)
  private long invoiceOutstandingMinor;

  @Column(name = "refundable_payment_minor", nullable = false, updatable = false)
  private long refundablePaymentMinor;

  @Column(name = "created_by", nullable = false, updatable = false)
  private Long createdBy;

  @Column(name = "correlation_id", nullable = false, updatable = false)
  private Long correlationId;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;
}
