package com.freightpay.vendor.domain.command;

import com.freightpay.audit.domain.command.RecordAuditEventCommand;
import com.freightpay.audit.domain.command.RecordAuditEventCommand.RecordAuditEventCommandData;
import com.freightpay.audit.domain.entity.AuditEvent;
import com.freightpay.common.dto.MutationResult;
import com.freightpay.common.multitenant.TenantContextThreadLocal;
import com.freightpay.identity.domain.exception.ForbiddenException;
import com.freightpay.vendor.domain.entity.Vendor;
import com.freightpay.vendor.domain.exception.VendorNotFoundException;
import com.freightpay.vendor.domain.repository.VendorRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class ArchiveVendorCommand {

  private final VendorRepository vendorRepository;
  private final RecordAuditEventCommand recordAuditEventCommand;
  private final Clock clock;

  @Transactional
  public MutationResult<Vendor> execute(UUID vendorId) {
    if (!TenantContextThreadLocal.requireTenantContext().getRoles().contains("AP_ADMIN")) {
      throw new ForbiddenException("Only AP Admin may archive vendors");
    }
    Vendor vendor =
        vendorRepository
            .findById(vendorId)
            .orElseThrow(() -> new VendorNotFoundException(vendorId));

    boolean changed = vendor.isActive();
    if (changed) {
      vendor.setActive(false);
      vendor.setUpdatedAt(Instant.now(clock));
      vendorRepository.save(vendor);
    }
    AuditEvent auditEvent =
        recordAuditEventCommand.execute(
            RecordAuditEventCommandData.builder()
                .action("VENDOR_ARCHIVED")
                .targetType("Vendor")
                .targetId(vendor.getId())
                .metadata(Map.of("changed", changed))
                .build());
    return new MutationResult<>(vendor, auditEvent.getCorrelationId());
  }
}
