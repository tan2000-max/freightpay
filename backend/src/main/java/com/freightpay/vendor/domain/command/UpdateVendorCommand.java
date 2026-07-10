package com.freightpay.vendor.domain.command;

import com.freightpay.audit.domain.command.RecordAuditEventCommand;
import com.freightpay.audit.domain.command.RecordAuditEventCommand.RecordAuditEventCommandData;
import com.freightpay.audit.domain.entity.AuditEvent;
import com.freightpay.common.dto.MutationResult;
import com.freightpay.common.money.Currency;
import com.freightpay.common.multitenant.TenantContext;
import com.freightpay.common.multitenant.TenantContextThreadLocal;
import com.freightpay.common.text.TextNormalizer;
import com.freightpay.common.validation.CommandValidator;
import com.freightpay.identity.domain.exception.ForbiddenException;
import com.freightpay.vendor.domain.entity.Vendor;
import com.freightpay.vendor.domain.exception.VendorConflictException;
import com.freightpay.vendor.domain.exception.VendorNotAvailableException;
import com.freightpay.vendor.domain.exception.VendorNotFoundException;
import com.freightpay.vendor.domain.repository.VendorRepository;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import lombok.Builder;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class UpdateVendorCommand {

  private final VendorRepository vendorRepository;
  private final RecordAuditEventCommand recordAuditEventCommand;
  private final CommandValidator commandValidator;
  private final Clock clock;

  @Transactional
  public MutationResult<Vendor> execute(UpdateVendorCommandData data) {
    TenantContext tenantContext = TenantContextThreadLocal.requireTenantContext();
    if (!tenantContext.getRoles().contains("AP_ADMIN")
        && !tenantContext.getRoles().contains("AP_OPERATOR")) {
      throw new ForbiddenException("Only AP Admin or AP Operator may update vendors");
    }
    commandValidator.validate(data);

    Vendor vendor =
        vendorRepository
            .findById(data.getVendorId())
            .orElseThrow(() -> new VendorNotFoundException(data.getVendorId()));
    if (!vendor.isActive()) {
      throw new VendorNotAvailableException();
    }
    String externalReference = TextNormalizer.display(data.getExternalReference());
    String normalizedReference = TextNormalizer.key(externalReference);
    if (normalizedReference != null
        && vendorRepository.existsByExternalReferenceNormalizedAndIdNot(
            normalizedReference, vendor.getId())) {
      throw new VendorConflictException("Vendor external reference already exists");
    }

    vendor.setName(TextNormalizer.display(data.getName()));
    vendor.setExternalReference(externalReference);
    vendor.setExternalReferenceNormalized(normalizedReference);
    vendor.setRemittanceEmail(TextNormalizer.display(data.getRemittanceEmail()));
    vendor.setDefaultCurrency(data.getDefaultCurrency());
    vendor.setDefaultPaymentTermsDays(data.getDefaultPaymentTermsDays());
    vendor.setUpdatedAt(Instant.now(clock));
    Vendor saved = vendorRepository.save(vendor);

    AuditEvent auditEvent =
        recordAuditEventCommand.execute(
            RecordAuditEventCommandData.builder()
                .action("VENDOR_UPDATED")
                .targetType("Vendor")
                .targetId(saved.getId())
                .metadata(
                    Map.of(
                        "name", saved.getName(),
                        "currency", saved.getDefaultCurrency().name()))
                .build());
    return new MutationResult<>(saved, auditEvent.getCorrelationId());
  }

  @Builder
  @Data
  public static class UpdateVendorCommandData {
    @NotNull private UUID vendorId;

    @NotBlank
    @Size(max = 160)
    private String name;

    @Size(max = 100)
    private String externalReference;

    @Email
    @Size(max = 320)
    private String remittanceEmail;

    @NotNull private Currency defaultCurrency;

    @Min(0)
    @Max(365)
    private int defaultPaymentTermsDays;
  }
}
