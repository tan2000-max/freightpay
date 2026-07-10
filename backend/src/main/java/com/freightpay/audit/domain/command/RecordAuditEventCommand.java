package com.freightpay.audit.domain.command;

import com.freightpay.audit.domain.entity.AuditEvent;
import com.freightpay.audit.domain.repository.AuditEventRepository;
import com.freightpay.common.idgen.IdGenerator;
import com.freightpay.common.multitenant.TenantContext;
import com.freightpay.common.multitenant.TenantContextThreadLocal;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.TreeMap;
import lombok.Builder;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Component
@RequiredArgsConstructor
public class RecordAuditEventCommand {

  private final AuditEventRepository auditEventRepository;
  private final IdGenerator<Long> idGenerator;
  private final Clock clock;
  private final ObjectMapper objectMapper;

  @Transactional
  public AuditEvent execute(RecordAuditEventCommandData data) {
    TenantContext tenantContext = TenantContextThreadLocal.requireTenantContext();

    AuditEvent event = new AuditEvent();
    event.setId(idGenerator.newId());
    event.setActorUserId(tenantContext.getUserId());
    event.setActorMembershipId(tenantContext.getMembershipId());
    event.setAction(data.getAction());
    event.setTargetType(data.getTargetType());
    event.setTargetId(String.valueOf(data.getTargetId()));
    event.setCorrelationId(
        data.getCorrelationId() == null ? idGenerator.newId() : data.getCorrelationId());
    event.setMetadataJson(serialize(data.getMetadata()));
    event.setOccurredAt(Instant.now(clock));
    return auditEventRepository.save(event);
  }

  private String serialize(Map<String, ?> metadata) {
    try {
      return objectMapper.writeValueAsString(new TreeMap<>(metadata));
    } catch (JacksonException exception) {
      throw new IllegalArgumentException("Audit metadata cannot be serialized", exception);
    }
  }

  @Builder
  @Data
  public static class RecordAuditEventCommandData {
    private String action;
    private String targetType;
    private Object targetId;
    private Long correlationId;

    @Builder.Default private Map<String, ?> metadata = Map.of();
  }
}
