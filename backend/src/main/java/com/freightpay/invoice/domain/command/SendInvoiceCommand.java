package com.freightpay.invoice.domain.command;

import com.freightpay.account.domain.entity.Account;
import com.freightpay.account.domain.service.AccountService;
import com.freightpay.audit.domain.command.RecordAuditEventCommand;
import com.freightpay.audit.domain.command.RecordAuditEventCommand.RecordAuditEventCommandData;
import com.freightpay.common.dto.MutationResult;
import com.freightpay.common.money.Currency;
import com.freightpay.common.multitenant.TenantContext;
import com.freightpay.common.multitenant.TenantContextThreadLocal;
import com.freightpay.fx.domain.service.CumulativeAllocation;
import com.freightpay.fx.domain.service.ExchangeRateSnapshot;
import com.freightpay.fx.domain.service.FxService;
import com.freightpay.identity.domain.entity.Tenant;
import com.freightpay.identity.domain.exception.ForbiddenException;
import com.freightpay.identity.domain.repository.TenantRepository;
import com.freightpay.invoice.domain.entity.Invoice;
import com.freightpay.invoice.domain.entity.InvoiceLine;
import com.freightpay.invoice.domain.entity.InvoiceState;
import com.freightpay.invoice.domain.exception.InvoiceNotFoundException;
import com.freightpay.invoice.domain.repository.InvoiceLineRepository;
import com.freightpay.invoice.domain.repository.InvoiceRepository;
import com.freightpay.ledger.domain.entity.EntrySide;
import com.freightpay.ledger.domain.entity.Journal;
import com.freightpay.ledger.domain.entity.JournalType;
import com.freightpay.ledger.domain.repository.JournalRepository;
import com.freightpay.ledger.domain.service.LedgerPostingService;
import com.freightpay.ledger.domain.service.PostingDraft;
import com.freightpay.ledger.domain.service.PostingLine;
import com.freightpay.vendor.domain.service.VendorService;
import com.freightpay.vendor.domain.service.VendorSnapshot;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class SendInvoiceCommand {

  private final InvoiceRepository invoiceRepository;
  private final InvoiceLineRepository invoiceLineRepository;
  private final VendorService vendorService;
  private final AccountService accountService;
  private final FxService fxService;
  private final TenantRepository tenantRepository;
  private final LedgerPostingService ledgerPostingService;
  private final JournalRepository journalRepository;
  private final RecordAuditEventCommand recordAuditEventCommand;
  private final Clock clock;

  @Transactional
  public MutationResult<Invoice> execute(Long invoiceId) {
    TenantContext tenantContext = TenantContextThreadLocal.requireTenantContext();
    if (!tenantContext.getRoles().contains("AP_ADMIN")
        && !tenantContext.getRoles().contains("AP_OPERATOR")) {
      throw new ForbiddenException("Only AP Admin or AP Operator may send invoices");
    }
    if (invoiceId == null) {
      throw new IllegalArgumentException("Invoice ID is required");
    }

    Invoice invoice =
        invoiceRepository
            .findLockedById(invoiceId)
            .orElseThrow(() -> new InvoiceNotFoundException(invoiceId));
    if (invoice.getState() != InvoiceState.DRAFT) {
      Journal journal =
          journalRepository
              .findById(invoice.getJournalId())
              .orElseThrow(() -> new IllegalStateException("Sent invoice journal was not found"));
      recordAuditEventCommand.execute(
          RecordAuditEventCommandData.builder()
              .action("INVOICE_SEND_REPLAYED")
              .targetType("Invoice")
              .targetId(invoice.getId())
              .correlationId(journal.getCorrelationId())
              .metadata(Map.of("journalId", journal.getId()))
              .build());
      return new MutationResult<>(invoice, journal.getCorrelationId());
    }

    Tenant tenant =
        tenantRepository
            .findById(tenantContext.getTenantId())
            .filter(Tenant::isActive)
            .orElseThrow(() -> new ForbiddenException("Tenant is not active"));
    Currency baseCurrency = Currency.valueOf(tenant.getBaseCurrency());
    LocalDate tenantToday = LocalDate.now(clock.withZone(ZoneId.of(tenant.getTimeZone())));
    ExchangeRateSnapshot rate = fxService.snapshotFor(tenantToday);
    long settlementTotal =
        fxService.convertRequiredPositive(
            invoice.getInvoiceTotalMinor(),
            invoice.getInvoiceCurrency(),
            invoice.getSettlementCurrency(),
            rate);
    long baseTotal =
        fxService.convertRequiredPositive(
            invoice.getInvoiceTotalMinor(), invoice.getInvoiceCurrency(), baseCurrency, rate);

    VendorSnapshot vendor = vendorService.snapshot(invoice.getVendorId());
    Account accountsPayable = accountService.requireAccountsPayable(invoice.getInvoiceCurrency());
    List<InvoiceLine> invoiceLines =
        invoiceLineRepository.findByInvoiceIdOrderBySequenceAsc(invoice.getId());
    if (invoiceLines.isEmpty()) {
      throw new IllegalStateException("Invoice has no lines");
    }

    long cumulativeInvoice = 0;
    long cumulativeBase = 0;
    List<PostingLine> postingLines = new ArrayList<>(invoiceLines.size() + 1);
    Instant now = Instant.now(clock);
    for (InvoiceLine invoiceLine : invoiceLines) {
      accountService.requireExpense(
          invoiceLine.getExpenseAccountId(), invoice.getInvoiceCurrency());
      long proposedCumulative = Math.addExact(cumulativeInvoice, invoiceLine.getLineTotalMinor());
      CumulativeAllocation.Allocation allocation =
          CumulativeAllocation.allocate(
              invoice.getInvoiceTotalMinor(),
              invoice.getInvoiceTotalMinor(),
              baseTotal,
              proposedCumulative,
              cumulativeInvoice,
              cumulativeBase);
      cumulativeInvoice = proposedCumulative;
      cumulativeBase = Math.addExact(cumulativeBase, allocation.getBaseMinor());
      invoiceLine.setBaseAmountMinor(allocation.getBaseMinor());
      invoiceLine.setUpdatedAt(now);
      postingLines.add(
          PostingLine.builder()
              .accountId(invoiceLine.getExpenseAccountId())
              .side(EntrySide.DEBIT)
              .nativeAmountMinor(invoiceLine.getLineTotalMinor())
              .nativeCurrency(invoice.getInvoiceCurrency())
              .baseAmountMinor(allocation.getBaseMinor())
              .baseCurrency(baseCurrency)
              .rateVersionId(rate.getRateId())
              .rateValue(rate.getRate())
              .build());
    }
    if (cumulativeInvoice != invoice.getInvoiceTotalMinor() || cumulativeBase != baseTotal) {
      throw new IllegalStateException("Invoice line allocation does not reconcile to its total");
    }
    postingLines.add(
        PostingLine.builder()
            .accountId(accountsPayable.getId())
            .side(EntrySide.CREDIT)
            .nativeAmountMinor(invoice.getInvoiceTotalMinor())
            .nativeCurrency(invoice.getInvoiceCurrency())
            .baseAmountMinor(baseTotal)
            .baseCurrency(baseCurrency)
            .rateVersionId(rate.getRateId())
            .rateValue(rate.getRate())
            .build());

    Journal journal =
        ledgerPostingService.post(
            PostingDraft.builder()
                .journalType(JournalType.INVOICE)
                .businessReference("INVOICE:" + invoice.getId())
                .effectiveDate(invoice.getInvoiceDate())
                .description("Invoice " + invoice.getInvoiceNumber() + " from " + vendor.getName())
                .baseCurrency(baseCurrency)
                .lines(postingLines)
                .build());
    invoiceLineRepository.saveAll(invoiceLines);

    invoice.setSettlementTotalMinor(settlementTotal);
    invoice.setBaseTotalMinor(baseTotal);
    invoice.setRateVersionId(rate.getRateId());
    invoice.setRateValue(rate.getRate());
    invoice.setRateEffectiveDate(rate.getEffectiveDate());
    invoice.setVendorNameSnapshot(vendor.getName());
    invoice.setVendorReferenceSnapshot(vendor.getExternalReference());
    invoice.setVendorEmailSnapshot(vendor.getRemittanceEmail());
    invoice.setApAccountId(accountsPayable.getId());
    invoice.setJournalId(journal.getId());
    invoice.setSentAt(now);
    invoice.setSentBy(tenantContext.getUserId());
    invoice.setUpdatedAt(now);
    invoice.setState(InvoiceState.SENT);
    Invoice sent = invoiceRepository.saveAndFlush(invoice);

    recordAuditEventCommand.execute(
        RecordAuditEventCommandData.builder()
            .action("INVOICE_SENT")
            .targetType("Invoice")
            .targetId(sent.getId())
            .correlationId(journal.getCorrelationId())
            .metadata(
                Map.of(
                    "journalId", journal.getId(),
                    "invoiceTotalMinor", sent.getInvoiceTotalMinor(),
                    "settlementTotalMinor", sent.getSettlementTotalMinor(),
                    "invoiceCurrency", sent.getInvoiceCurrency().name(),
                    "settlementCurrency", sent.getSettlementCurrency().name()))
            .build());
    return new MutationResult<>(sent, journal.getCorrelationId());
  }
}
