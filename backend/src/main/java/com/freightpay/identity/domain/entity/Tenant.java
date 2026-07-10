package com.freightpay.identity.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.Data;

@Entity
@Table(name = "tenant", schema = "identity_schema")
@Data
public class Tenant {

  @Id private UUID id;

  @Column(name = "public_key", nullable = false, unique = true)
  private String publicKey;

  @Column(nullable = false)
  private String name;

  @Column(name = "base_currency", nullable = false, length = 3)
  private String baseCurrency;

  @Column(name = "time_zone", nullable = false)
  private String timeZone;

  @Column(nullable = false)
  private boolean active;

  @Column(name = "first_posted_at")
  private Instant firstPostedAt;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;
}
