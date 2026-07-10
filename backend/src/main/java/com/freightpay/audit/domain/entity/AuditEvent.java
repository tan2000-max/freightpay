package com.freightpay.audit.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Data;
import org.hibernate.annotations.TenantId;

@Entity
@Table(name = "audit_event", schema = "audit_schema")
@Data
public class AuditEvent {

  @Id private Long id;

  @TenantId
  @Column(name = "tenant_id", nullable = false, updatable = false)
  private Long tenantId;

  @Column(name = "actor_user_id", updatable = false)
  private Long actorUserId;

  @Column(name = "actor_membership_id", updatable = false)
  private Long actorMembershipId;

  @Column(nullable = false, updatable = false)
  private String action;

  @Column(name = "target_type", nullable = false, updatable = false)
  private String targetType;

  @Column(name = "target_id", nullable = false, updatable = false)
  private String targetId;

  @Column(name = "correlation_id", nullable = false, updatable = false)
  private Long correlationId;

  @Column(name = "metadata_json", nullable = false, updatable = false)
  private String metadataJson;

  @Column(name = "occurred_at", nullable = false, updatable = false)
  private Instant occurredAt;
}
