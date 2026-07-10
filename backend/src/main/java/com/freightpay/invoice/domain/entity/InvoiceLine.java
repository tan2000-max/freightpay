package com.freightpay.invoice.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.Data;
import org.hibernate.annotations.TenantId;

@Entity
@Table(name = "invoice_line", schema = "invoice_schema")
@Data
public class InvoiceLine {

  @Id private Long id;

  @TenantId
  @Column(name = "tenant_id", nullable = false, updatable = false)
  private Long tenantId;

  @Column(name = "invoice_id", nullable = false, updatable = false)
  private Long invoiceId;

  @Column(nullable = false)
  private int sequence;

  @Column(nullable = false, length = 500)
  private String description;

  @Column(nullable = false, precision = 19, scale = 4)
  private BigDecimal quantity;

  @Column(name = "unit_price_minor", nullable = false)
  private long unitPriceMinor;

  @Column(name = "line_total_minor", nullable = false)
  private long lineTotalMinor;

  @Column(name = "base_amount_minor")
  private Long baseAmountMinor;

  @Column(name = "expense_account_id", nullable = false)
  private Long expenseAccountId;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;
}
