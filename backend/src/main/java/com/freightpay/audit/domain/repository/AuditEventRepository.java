package com.freightpay.audit.domain.repository;

import com.freightpay.audit.domain.entity.AuditEvent;
import com.freightpay.common.repository.FreightPayRepository;
import java.util.List;
import org.springframework.data.domain.Pageable;

public interface AuditEventRepository extends FreightPayRepository<AuditEvent, Long> {

  List<AuditEvent> findByOrderByIdDesc(Pageable pageable);

  List<AuditEvent> findByIdLessThanOrderByIdDesc(Long eventId, Pageable pageable);
}
