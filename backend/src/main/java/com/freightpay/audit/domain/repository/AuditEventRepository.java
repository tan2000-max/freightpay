package com.freightpay.audit.domain.repository;

import com.freightpay.audit.domain.entity.AuditEvent;
import com.freightpay.common.repository.FreightPayRepository;
import java.util.UUID;

public interface AuditEventRepository extends FreightPayRepository<AuditEvent, UUID> {}
