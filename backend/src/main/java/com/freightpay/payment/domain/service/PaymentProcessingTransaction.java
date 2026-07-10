package com.freightpay.payment.domain.service;

import com.freightpay.account.domain.entity.Account;
import com.freightpay.account.domain.exception.AccountNotFoundException;
import com.freightpay.account.domain.exception.AccountNotPostableException;
import com.freightpay.account.domain.service.AccountService;
import com.freightpay.audit.domain.command.RecordAuditEventCommand;
import com.freightpay.audit.domain.command.RecordAuditEventCommand.RecordAuditEventCommandData;
import com.freightpay.common.idgen.IdGenerator;
import com.freightpay.common.money.Currency;
import com.freightpay.common.multitenant.TenantContext;
import com.freightpay.common.multitenant.TenantContextThreadLocal;
import com.freightpay.fx.domain.service.CumulativeAllocation;
import com.freightpay.identity.domain.entity.Tenant;
import com.freightpay.identity.domain.exception.ForbiddenException;
import com.freightpay.identity.domain.repository.TenantRepository;
import com.freightpay.invoice.domain.entity.Invoice;
import com.freightpay.invoice.domain.entity.InvoiceState;
import com.freightpay.invoice.domain.service.InvoiceSettlementService;
import com.freightpay.ledger.domain.entity.EntrySide;
import com.freightpay.ledger.domain.entity.Journal;
import com.freightpay.ledger.domain.entity.JournalType;
import com.freightpay.ledger.domain.service.LedgerPostingService;
import com.freightpay.ledger.domain.service.PostingDraft;
import com.freightpay.ledger.domain.service.PostingLine;
import com.freightpay.payment.domain.dto.PaymentAttempt;
import com.freightpay.payment.domain.dto.PaymentResult;
import com.freightpay.payment.domain.entity.Payment;
import com.freightpay.payment.domain.entity.PaymentApplication;
import com.freightpay.payment.domain.entity.PaymentOutcome;
import com.freightpay.payment.domain.entity.PaymentRejectionCode;
import com.freightpay.payment.domain.exception.PaymentIdempotencyConflictException;
import com.freightpay.payment.domain.repository.PaymentApplicationRepository;
import com.freightpay.payment.domain.repository.PaymentRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class PaymentProcessingTransaction {

  private final PaymentRepository paymentRepository;
  private final PaymentApplicationRepository paymentApplicationRepository;
  private final PaymentCoverageService paymentCoverageService;
  private final InvoiceSettlementService invoiceSettlementService;
  private final RefundCoveragePort refundCoveragePort;
  private final AccountService accountService;
  private final TenantRepository tenantRepository;
  private final LedgerPostingService ledgerPostingService;
  private final RecordAuditEventCommand recordAuditEventCommand;
  private final IdGenerator<Long> idGenerator;
  private final Clock clock;

  @Transactional
  public PaymentResult apply(PaymentAttempt attempt) {
    Payment existing =
        paymentRepository
            .findByProviderAndProviderPaymentId(
                attempt.getProvider(), attempt.getProviderPaymentId())
            .orElse(null);
    if (existing != null) {
      return replay(existing, attempt);
    }

    Invoice invoice = invoiceSettlementService.lock(attempt.getInvoiceId());
    existing =
        paymentRepository
            .findByProviderAndProviderPaymentId(
                attempt.getProvider(), attempt.getProviderPaymentId())
            .orElse(null);
    if (existing != null) {
      return replay(existing, attempt);
    }

    TenantContext tenantContext = TenantContextThreadLocal.requireTenantContext();
    Tenant tenant =
        tenantRepository
            .findById(tenantContext.getTenantId())
            .filter(Tenant::isActive)
            .orElseThrow(() -> new ForbiddenException("Tenant is not active"));
    Currency baseCurrency = Currency.valueOf(tenant.getBaseCurrency());
    PaymentCoverage paid = paymentCoverageService.forInvoice(invoice.getId());
    long currentSettlement = paid.getSettlementMinor();
    long currentInvoice = paid.getInvoiceMinor();
    long currentBase = paid.getBaseMinor();
    RefundCoverage refunded = refundCoveragePort.forInvoice(invoice.getId());
    if (refunded.getSettlementMinor() > currentSettlement
        || refunded.getInvoiceMinor() > currentInvoice
        || refunded.getBaseMinor() > currentBase) {
      throw new IllegalStateException("Refund coverage exceeds successful payment coverage");
    }
    currentSettlement = Math.subtractExact(currentSettlement, refunded.getSettlementMinor());
    currentInvoice = Math.subtractExact(currentInvoice, refunded.getInvoiceMinor());
    currentBase = Math.subtractExact(currentBase, refunded.getBaseMinor());
    if (currentInvoice > invoice.getInvoiceTotalMinor()
        || (invoice.getBaseTotalMinor() != null && currentBase > invoice.getBaseTotalMinor())
        || (invoice.getSettlementTotalMinor() != null
            && currentSettlement > invoice.getSettlementTotalMinor())) {
      throw new IllegalStateException("Payment coverage exceeds the invoice lifecycle anchors");
    }

    Payment payment = new Payment();
    payment.setId(idGenerator.newId());
    payment.setProvider(attempt.getProvider());
    payment.setProviderPaymentId(attempt.getProviderPaymentId());
    payment.setPayloadFingerprint(attempt.getPayloadFingerprint());
    payment.setInvoiceId(invoice.getId());
    payment.setSourceAccountId(attempt.getSourceAccountId());
    payment.setSourceAmountMinor(attempt.getAmountMinor());
    payment.setSourceCurrency(attempt.getCurrency());
    payment.setInvoiceCurrency(invoice.getInvoiceCurrency());
    payment.setBaseCurrency(baseCurrency);
    payment.setOccurredAt(attempt.getOccurredAt());
    payment.setCreatedAt(Instant.now(clock));

    long outstandingInvoice = Math.subtractExact(invoice.getInvoiceTotalMinor(), currentInvoice);
    if (invoice.getState() == InvoiceState.DRAFT) {
      return reject(
          payment,
          PaymentRejectionCode.INVOICE_NOT_PAYABLE,
          "Invoice must be sent before payment",
          outstandingInvoice,
          0);
    }
    long availableSettlement =
        Math.subtractExact(invoice.getSettlementTotalMinor(), currentSettlement);
    if (attempt.getCurrency() != invoice.getSettlementCurrency()) {
      return reject(
          payment,
          PaymentRejectionCode.CURRENCY_MISMATCH,
          "Payment currency must match the locked settlement currency",
          outstandingInvoice,
          availableSettlement);
    }

    Account sourceAccount;
    try {
      sourceAccount =
          accountService.requireAsset(
              attempt.getSourceAccountId(), invoice.getSettlementCurrency());
    } catch (AccountNotFoundException | AccountNotPostableException exception) {
      return reject(
          payment,
          PaymentRejectionCode.SOURCE_ACCOUNT_INVALID,
          "Payment source account is unavailable or incompatible",
          outstandingInvoice,
          availableSettlement);
    }
    long proposedSettlement = Math.addExact(currentSettlement, attempt.getAmountMinor());
    if (proposedSettlement > invoice.getSettlementTotalMinor()) {
      return reject(
          payment,
          PaymentRejectionCode.OVERPAYMENT,
          "Payment exceeds the locked settlement remainder",
          outstandingInvoice,
          availableSettlement);
    }

    CumulativeAllocation.Allocation allocation =
        CumulativeAllocation.allocate(
            invoice.getSettlementTotalMinor(),
            invoice.getInvoiceTotalMinor(),
            invoice.getBaseTotalMinor(),
            proposedSettlement,
            currentInvoice,
            currentBase);
    if (allocation.getInvoiceMinor() <= 0 || allocation.getBaseMinor() <= 0) {
      return reject(
          payment,
          PaymentRejectionCode.AMOUNT_BELOW_MINIMUM_EFFECT,
          "Payment produces no positive invoice or base-currency effect",
          outstandingInvoice,
          availableSettlement);
    }
    if (allocation.getInvoiceMinor() > outstandingInvoice) {
      return reject(
          payment,
          PaymentRejectionCode.OVERPAYMENT,
          "Payment exceeds the invoice remainder",
          outstandingInvoice,
          availableSettlement);
    }

    long newOutstanding = Math.subtractExact(outstandingInvoice, allocation.getInvoiceMinor());
    long newAvailableSettlement = Math.subtractExact(availableSettlement, attempt.getAmountMinor());
    Journal journal =
        ledgerPostingService.post(
            PostingDraft.builder()
                .journalType(JournalType.PAYMENT)
                .businessReference("PAYMENT:" + payment.getId())
                .effectiveDate(
                    attempt.getOccurredAt().atZone(ZoneId.of(tenant.getTimeZone())).toLocalDate())
                .description(
                    "Payment "
                        + attempt.getProviderPaymentId()
                        + " for invoice "
                        + invoice.getInvoiceNumber())
                .baseCurrency(baseCurrency)
                .line(
                    PostingLine.builder()
                        .accountId(invoice.getApAccountId())
                        .side(EntrySide.DEBIT)
                        .nativeAmountMinor(allocation.getInvoiceMinor())
                        .nativeCurrency(invoice.getInvoiceCurrency())
                        .baseAmountMinor(allocation.getBaseMinor())
                        .baseCurrency(baseCurrency)
                        .rateVersionId(invoice.getRateVersionId())
                        .rateValue(invoice.getRateValue())
                        .build())
                .line(
                    PostingLine.builder()
                        .accountId(sourceAccount.getId())
                        .side(EntrySide.CREDIT)
                        .nativeAmountMinor(attempt.getAmountMinor())
                        .nativeCurrency(invoice.getSettlementCurrency())
                        .baseAmountMinor(allocation.getBaseMinor())
                        .baseCurrency(baseCurrency)
                        .rateVersionId(invoice.getRateVersionId())
                        .rateValue(invoice.getRateValue())
                        .build())
                .build());

    payment.setOutcome(PaymentOutcome.APPLIED);
    payment.setAppliedInvoiceAmountMinor(allocation.getInvoiceMinor());
    payment.setBaseAmountMinor(allocation.getBaseMinor());
    payment.setRateVersionId(invoice.getRateVersionId());
    payment.setRateValue(invoice.getRateValue());
    payment.setJournalId(journal.getId());
    payment.setInvoiceOutstandingMinor(newOutstanding);
    payment.setAvailableSettlementMinor(newAvailableSettlement);
    payment.setCorrelationId(journal.getCorrelationId());
    Payment saved = paymentRepository.saveAndFlush(payment);

    PaymentApplication application = new PaymentApplication();
    application.setId(idGenerator.newId());
    application.setPaymentId(saved.getId());
    application.setInvoiceId(invoice.getId());
    application.setSourceAccountId(sourceAccount.getId());
    application.setSettlementAmountMinor(attempt.getAmountMinor());
    application.setSettlementCurrency(invoice.getSettlementCurrency());
    application.setInvoiceAmountMinor(allocation.getInvoiceMinor());
    application.setInvoiceCurrency(invoice.getInvoiceCurrency());
    application.setBaseAmountMinor(allocation.getBaseMinor());
    application.setBaseCurrency(baseCurrency);
    application.setRateVersionId(invoice.getRateVersionId());
    application.setRateValue(invoice.getRateValue());
    application.setCreatedAt(payment.getCreatedAt());
    paymentApplicationRepository.saveAndFlush(application);
    if (newOutstanding == 0) {
      invoiceSettlementService.markPaid(invoice, payment.getCreatedAt());
    }

    recordAuditEventCommand.execute(
        RecordAuditEventCommandData.builder()
            .action("PAYMENT_APPLIED")
            .targetType("Payment")
            .targetId(saved.getId())
            .correlationId(saved.getCorrelationId())
            .metadata(
                Map.of(
                    "invoiceId", invoice.getId(),
                    "provider", saved.getProvider(),
                    "sourceAmountMinor", saved.getSourceAmountMinor(),
                    "appliedInvoiceAmountMinor", saved.getAppliedInvoiceAmountMinor(),
                    "invoiceOutstandingMinor", saved.getInvoiceOutstandingMinor()))
            .build());
    return new PaymentResult(saved, false);
  }

  private PaymentResult replay(Payment payment, PaymentAttempt attempt) {
    if (!payment.getPayloadFingerprint().equals(attempt.getPayloadFingerprint())) {
      throw new PaymentIdempotencyConflictException();
    }
    return new PaymentResult(payment, true);
  }

  private PaymentResult reject(
      Payment payment,
      PaymentRejectionCode code,
      String detail,
      long outstandingInvoice,
      long availableSettlement) {
    payment.setOutcome(PaymentOutcome.REJECTED);
    payment.setRejectionCode(code);
    payment.setRejectionDetail(detail);
    payment.setInvoiceOutstandingMinor(outstandingInvoice);
    payment.setAvailableSettlementMinor(availableSettlement);
    payment.setCorrelationId(idGenerator.newId());
    Payment saved = paymentRepository.saveAndFlush(payment);
    recordAuditEventCommand.execute(
        RecordAuditEventCommandData.builder()
            .action("PAYMENT_REJECTED")
            .targetType("Payment")
            .targetId(saved.getId())
            .correlationId(saved.getCorrelationId())
            .metadata(
                Map.of(
                    "invoiceId", saved.getInvoiceId(),
                    "provider", saved.getProvider(),
                    "rejectionCode", saved.getRejectionCode().name(),
                    "sourceAmountMinor", saved.getSourceAmountMinor(),
                    "invoiceOutstandingMinor", saved.getInvoiceOutstandingMinor()))
            .build());
    return new PaymentResult(saved, false);
  }
}
