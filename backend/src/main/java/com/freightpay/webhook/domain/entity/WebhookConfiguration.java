package com.freightpay.webhook.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Data;
import org.hibernate.annotations.TenantId;

@Entity
@Table(name = "webhook_configuration", schema = "webhook_schema")
@Data
public class WebhookConfiguration {

  @Id private Long id;

  @TenantId
  @Column(name = "tenant_id", nullable = false, updatable = false)
  private Long tenantId;

  @Column(name = "public_key", nullable = false, length = 100)
  private String publicKey;

  @Column(name = "current_secret_ciphertext", nullable = false)
  private String currentSecretCiphertext;

  @Column(name = "previous_secret_ciphertext")
  private String previousSecretCiphertext;

  @Column(name = "previous_valid_until")
  private Instant previousValidUntil;

  @Column(nullable = false)
  private boolean active;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;
}
