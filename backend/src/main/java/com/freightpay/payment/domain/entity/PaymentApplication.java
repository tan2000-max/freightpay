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
@Table(name = "payment_application", schema = "payment_schema")
@Data
public class PaymentApplication {

  @Id private Long id;

  @TenantId
  @Column(name = "tenant_id", nullable = false, updatable = false)
  private Long tenantId;

  @Column(name = "payment_id", nullable = false, updatable = false)
  private Long paymentId;

  @Column(name = "invoice_id", nullable = false, updatable = false)
  private Long invoiceId;

  @Column(name = "source_account_id", nullable = false, updatable = false)
  private Long sourceAccountId;

  @Column(name = "settlement_amount_minor", nullable = false, updatable = false)
  private long settlementAmountMinor;

  @Enumerated(EnumType.STRING)
  @Column(name = "settlement_currency", nullable = false, updatable = false)
  private Currency settlementCurrency;

  @Column(name = "invoice_amount_minor", nullable = false, updatable = false)
  private long invoiceAmountMinor;

  @Enumerated(EnumType.STRING)
  @Column(name = "invoice_currency", nullable = false, updatable = false)
  private Currency invoiceCurrency;

  @Column(name = "base_amount_minor", nullable = false, updatable = false)
  private long baseAmountMinor;

  @Enumerated(EnumType.STRING)
  @Column(name = "base_currency", nullable = false, updatable = false)
  private Currency baseCurrency;

  @Column(name = "rate_version_id", nullable = false, updatable = false)
  private Long rateVersionId;

  @Column(name = "rate_value", nullable = false, precision = 19, scale = 12, updatable = false)
  private BigDecimal rateValue;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;
}
