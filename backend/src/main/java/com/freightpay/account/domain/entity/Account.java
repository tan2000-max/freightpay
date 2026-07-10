package com.freightpay.account.domain.entity;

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
@Table(name = "account", schema = "account_schema")
@Data
public class Account {

  @Id private UUID id;

  @TenantId
  @Column(name = "tenant_id", nullable = false, updatable = false)
  private UUID tenantId;

  @Column(nullable = false, length = 40, updatable = false)
  private String code;

  @Column(nullable = false, length = 160)
  private String name;

  @Enumerated(EnumType.STRING)
  @Column(name = "account_type", nullable = false, updatable = false)
  private AccountType accountType;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, updatable = false)
  private AccountPurpose purpose;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, updatable = false)
  private Currency currency;

  @Column(nullable = false)
  private boolean active;

  @Column(name = "first_entry_at")
  private Instant firstEntryAt;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;
}
