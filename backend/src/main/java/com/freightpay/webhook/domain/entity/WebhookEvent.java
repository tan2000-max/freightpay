package com.freightpay.webhook.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Data;
import org.hibernate.annotations.TenantId;

@Entity
@Table(name = "webhook_event", schema = "webhook_schema")
@Data
public class WebhookEvent {

  @Id private Long id;

  @TenantId
  @Column(name = "tenant_id", nullable = false, updatable = false)
  private Long tenantId;

  @Column(nullable = false, length = 80, updatable = false)
  private String provider;

  @Column(name = "event_id", nullable = false, length = 160, updatable = false)
  private String eventId;

  @Column(name = "payload_fingerprint", nullable = false, length = 64, updatable = false)
  private String payloadFingerprint;

  @Column(name = "outcome_code", nullable = false, length = 64, updatable = false)
  private String outcomeCode;

  @Column(name = "payment_id", nullable = false, updatable = false)
  private Long paymentId;

  @Column(name = "http_status", nullable = false, updatable = false)
  private int httpStatus;

  @Column(name = "correlation_id", nullable = false, updatable = false)
  private Long correlationId;

  @Column(name = "received_at", nullable = false, updatable = false)
  private Instant receivedAt;

  @Column(name = "completed_at", nullable = false, updatable = false)
  private Instant completedAt;
}
