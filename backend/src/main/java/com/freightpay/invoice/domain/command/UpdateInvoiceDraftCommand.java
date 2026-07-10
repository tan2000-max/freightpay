package com.freightpay.invoice.domain.command;

import com.freightpay.audit.domain.command.RecordAuditEventCommand;
import com.freightpay.audit.domain.command.RecordAuditEventCommand.RecordAuditEventCommandData;
import com.freightpay.audit.domain.entity.AuditEvent;
import com.freightpay.common.dto.MutationResult;
import com.freightpay.common.money.Currency;
import com.freightpay.common.multitenant.TenantContext;
import com.freightpay.common.multitenant.TenantContextThreadLocal;
import com.freightpay.common.validation.CommandValidator;
import com.freightpay.identity.domain.exception.ForbiddenException;
import com.freightpay.invoice.domain.command.CreateInvoiceDraftCommand.InvoiceLineData;
import com.freightpay.invoice.domain.entity.Invoice;
import com.freightpay.invoice.domain.entity.InvoiceState;
import com.freightpay.invoice.domain.exception.InvoiceImmutableException;
import com.freightpay.invoice.domain.exception.InvoiceNotFoundException;
import com.freightpay.invoice.domain.repository.InvoiceRepository;
import com.freightpay.invoice.domain.service.InvoiceDraftDetails;
import com.freightpay.invoice.domain.service.InvoiceDraftService;
import com.freightpay.invoice.domain.service.InvoiceLineDetails;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import lombok.Builder;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class UpdateInvoiceDraftCommand {

  private final InvoiceRepository invoiceRepository;
  private final InvoiceDraftService invoiceDraftService;
  private final RecordAuditEventCommand recordAuditEventCommand;
  private final CommandValidator commandValidator;

  @Transactional
  public MutationResult<Invoice> execute(UpdateInvoiceDraftCommandData data) {
    TenantContext tenantContext = TenantContextThreadLocal.requireTenantContext();
    if (!tenantContext.getRoles().contains("AP_ADMIN")
        && !tenantContext.getRoles().contains("AP_OPERATOR")) {
      throw new ForbiddenException("Only AP Admin or AP Operator may update invoice drafts");
    }
    commandValidator.validate(data);

    Invoice invoice =
        invoiceRepository
            .findById(data.getInvoiceId())
            .orElseThrow(() -> new InvoiceNotFoundException(data.getInvoiceId()));
    if (invoice.getState() != InvoiceState.DRAFT) {
      throw new InvoiceImmutableException();
    }

    Invoice saved =
        invoiceDraftService.save(
            invoice,
            InvoiceDraftDetails.builder()
                .vendorId(data.getVendorId())
                .invoiceNumber(data.getInvoiceNumber())
                .invoiceDate(data.getInvoiceDate())
                .dueDate(data.getDueDate())
                .invoiceCurrency(data.getInvoiceCurrency())
                .settlementCurrency(data.getSettlementCurrency())
                .notes(data.getNotes())
                .lines(
                    data.getLines().stream()
                        .map(
                            line ->
                                InvoiceLineDetails.builder()
                                    .description(line.getDescription())
                                    .quantity(line.getQuantity())
                                    .unitPriceMinor(line.getUnitPriceMinor())
                                    .expenseAccountId(line.getExpenseAccountId())
                                    .build())
                        .toList())
                .build());
    AuditEvent auditEvent =
        recordAuditEventCommand.execute(
            RecordAuditEventCommandData.builder()
                .action("INVOICE_DRAFT_UPDATED")
                .targetType("Invoice")
                .targetId(saved.getId())
                .metadata(
                    Map.of(
                        "vendorId", saved.getVendorId(),
                        "invoiceNumber", saved.getInvoiceNumber(),
                        "invoiceTotalMinor", saved.getInvoiceTotalMinor(),
                        "invoiceCurrency", saved.getInvoiceCurrency().name()))
                .build());
    return new MutationResult<>(saved, auditEvent.getCorrelationId());
  }

  @Builder
  @Data
  public static class UpdateInvoiceDraftCommandData {
    @NotNull private Long invoiceId;

    @NotNull private Long vendorId;

    @NotBlank
    @Size(max = 100)
    private String invoiceNumber;

    @NotNull private LocalDate invoiceDate;
    @NotNull private LocalDate dueDate;
    @NotNull private Currency invoiceCurrency;
    @NotNull private Currency settlementCurrency;

    @Size(max = 1000)
    private String notes;

    @NotEmpty
    @Size(max = 200)
    private List<@Valid InvoiceLineData> lines;
  }
}
