package com.freightpay.vendor.domain.entity;

import com.freightpay.common.money.Currency;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.Data;
import org.hibernate.annotations.TenantId;

@Entity
@Table(name = "vendor", schema = "vendor_schema")
@Data
public class Vendor {

  @Id private UUID id;

  @TenantId
  @Column(name = "tenant_id", nullable = false, updatable = false)
  private UUID tenantId;

  @Column(nullable = false, length = 160)
  private String name;

  @Column(name = "external_reference", length = 100)
  private String externalReference;

  @Column(name = "external_reference_normalized", length = 100)
  private String externalReferenceNormalized;

  @Column(name = "remittance_email", length = 320)
  private String remittanceEmail;

  @Enumerated(EnumType.STRING)
  @Column(name = "default_currency", nullable = false)
  private Currency defaultCurrency;

  @Column(name = "default_payment_terms_days", nullable = false)
  private int defaultPaymentTermsDays;

  @Column(nullable = false)
  private boolean active;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;
}
