package com.freightpay.refund.domain.service;

import com.freightpay.audit.domain.command.RecordAuditEventCommand;
import com.freightpay.audit.domain.command.RecordAuditEventCommand.RecordAuditEventCommandData;
import com.freightpay.common.idgen.IdGenerator;
import com.freightpay.common.multitenant.TenantContext;
import com.freightpay.common.multitenant.TenantContextThreadLocal;
import com.freightpay.fx.domain.service.CumulativeAllocation;
import com.freightpay.identity.domain.entity.Tenant;
import com.freightpay.identity.domain.exception.ForbiddenException;
import com.freightpay.identity.domain.repository.TenantRepository;
import com.freightpay.invoice.domain.entity.Invoice;
import com.freightpay.invoice.domain.service.InvoiceSettlementService;
import com.freightpay.ledger.domain.entity.EntrySide;
import com.freightpay.ledger.domain.entity.Journal;
import com.freightpay.ledger.domain.entity.JournalType;
import com.freightpay.ledger.domain.service.LedgerPostingService;
import com.freightpay.ledger.domain.service.PostingDraft;
import com.freightpay.ledger.domain.service.PostingLine;
import com.freightpay.payment.domain.entity.Payment;
import com.freightpay.payment.domain.entity.PaymentOutcome;
import com.freightpay.payment.domain.service.PaymentCoverage;
import com.freightpay.payment.domain.service.PaymentCoverageService;
import com.freightpay.payment.domain.service.PaymentRefundService;
import com.freightpay.payment.domain.service.RefundCoverage;
import com.freightpay.payment.domain.service.RefundCoveragePort;
import com.freightpay.refund.domain.dto.RefundAttempt;
import com.freightpay.refund.domain.dto.RefundResult;
import com.freightpay.refund.domain.entity.Refund;
import com.freightpay.refund.domain.entity.RefundOutcome;
import com.freightpay.refund.domain.entity.RefundRejectionCode;
import com.freightpay.refund.domain.exception.RefundConflictException;
import com.freightpay.refund.domain.exception.RefundIdempotencyConflictException;
import com.freightpay.refund.domain.repository.RefundRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class RefundProcessingTransaction {

  private final RefundRepository refundRepository;
  private final PaymentRefundService paymentRefundService;
  private final InvoiceSettlementService invoiceSettlementService;
  private final PaymentCoverageService paymentCoverageService;
  private final RefundCoveragePort refundCoveragePort;
  private final TenantRepository tenantRepository;
  private final LedgerPostingService ledgerPostingService;
  private final RecordAuditEventCommand recordAuditEventCommand;
  private final IdGenerator<Long> idGenerator;
  private final Clock clock;

  @Transactional
  public RefundResult create(RefundAttempt attempt) {
    Refund existing =
        refundRepository
            .findByProviderAndProviderRefundId(attempt.getProvider(), attempt.getProviderRefundId())
            .orElse(null);
    if (existing != null) {
      return replay(existing, attempt);
    }

    Payment payment = paymentRefundService.lock(attempt.getPaymentId());
    existing =
        refundRepository
            .findByProviderAndProviderRefundId(attempt.getProvider(), attempt.getProviderRefundId())
            .orElse(null);
    if (existing != null) {
      return replay(existing, attempt);
    }
    if (payment.getOutcome() != PaymentOutcome.APPLIED) {
      throw new RefundConflictException("Only an applied payment may be refunded");
    }
    Invoice invoice = invoiceSettlementService.lock(payment.getInvoiceId());

    TenantContext tenantContext = TenantContextThreadLocal.requireTenantContext();
    Tenant tenant =
        tenantRepository
            .findById(tenantContext.getTenantId())
            .filter(Tenant::isActive)
            .orElseThrow(() -> new ForbiddenException("Tenant is not active"));
    Instant now = Instant.now(clock);
    List<Refund> paymentRefunds =
        refundRepository.findByPaymentIdAndOutcomeOrderByCreatedAtAsc(
            payment.getId(), RefundOutcome.APPLIED);
    long refundedPrincipal = 0;
    long refundedInvoice = 0;
    long refundedBase = 0;
    for (Refund refund : paymentRefunds) {
      refundedPrincipal = Math.addExact(refundedPrincipal, refund.getPaymentAmountMinor());
      refundedInvoice = Math.addExact(refundedInvoice, refund.getInvoiceAmountMinor());
      refundedBase = Math.addExact(refundedBase, refund.getBaseAmountMinor());
    }
    if (refundedPrincipal > payment.getSourceAmountMinor()
        || refundedInvoice > payment.getAppliedInvoiceAmountMinor()
        || refundedBase > payment.getBaseAmountMinor()) {
      throw new IllegalStateException("Refund history exceeds the original payment");
    }

    PaymentCoverage paid = paymentCoverageService.forInvoice(invoice.getId());
    RefundCoverage refunded = refundCoveragePort.forInvoice(invoice.getId());
    if (refunded.getInvoiceMinor() > paid.getInvoiceMinor()) {
      throw new IllegalStateException("Refund coverage exceeds invoice payment coverage");
    }
    long outstandingBefore =
        Math.subtractExact(
            invoice.getInvoiceTotalMinor(),
            Math.subtractExact(paid.getInvoiceMinor(), refunded.getInvoiceMinor()));
    long refundablePrincipal =
        Math.subtractExact(payment.getSourceAmountMinor(), refundedPrincipal);

    Refund refund = new Refund();
    refund.setId(idGenerator.newId());
    refund.setPaymentId(payment.getId());
    refund.setInvoiceId(invoice.getId());
    refund.setProvider(attempt.getProvider());
    refund.setProviderRefundId(attempt.getProviderRefundId());
    refund.setPayloadFingerprint(attempt.getPayloadFingerprint());
    refund.setPaymentAmountMinor(attempt.getAmountMinor());
    refund.setPaymentCurrency(payment.getSourceCurrency());
    refund.setInvoiceCurrency(payment.getInvoiceCurrency());
    refund.setBaseCurrency(payment.getBaseCurrency());
    refund.setOriginalPaymentJournalId(payment.getJournalId());
    refund.setReason(attempt.getReason());
    refund.setCreatedBy(tenantContext.getUserId());
    refund.setCreatedAt(now);

    long proposedPrincipal = Math.addExact(refundedPrincipal, attempt.getAmountMinor());
    if (proposedPrincipal > payment.getSourceAmountMinor()) {
      return reject(
          refund,
          RefundRejectionCode.REFUND_EXCEEDS_PAYMENT,
          outstandingBefore,
          refundablePrincipal);
    }
    CumulativeAllocation.Allocation allocation =
        CumulativeAllocation.allocate(
            payment.getSourceAmountMinor(),
            payment.getAppliedInvoiceAmountMinor(),
            payment.getBaseAmountMinor(),
            proposedPrincipal,
            refundedInvoice,
            refundedBase);
    if (allocation.getInvoiceMinor() <= 0 || allocation.getBaseMinor() <= 0) {
      return reject(
          refund,
          RefundRejectionCode.AMOUNT_BELOW_MINIMUM_EFFECT,
          outstandingBefore,
          refundablePrincipal);
    }

    LocalDate effectiveDate = LocalDate.now(clock.withZone(ZoneId.of(tenant.getTimeZone())));
    Journal journal =
        ledgerPostingService.postHistoricalReversal(
            PostingDraft.builder()
                .journalType(JournalType.REFUND)
                .businessReference("REFUND:" + refund.getId())
                .effectiveDate(effectiveDate)
                .description(
                    "Refund "
                        + attempt.getProviderRefundId()
                        + " for payment "
                        + payment.getProviderPaymentId())
                .baseCurrency(payment.getBaseCurrency())
                .line(
                    PostingLine.builder()
                        .accountId(payment.getSourceAccountId())
                        .side(EntrySide.DEBIT)
                        .nativeAmountMinor(attempt.getAmountMinor())
                        .nativeCurrency(payment.getSourceCurrency())
                        .baseAmountMinor(allocation.getBaseMinor())
                        .baseCurrency(payment.getBaseCurrency())
                        .rateVersionId(payment.getRateVersionId())
                        .rateValue(payment.getRateValue())
                        .build())
                .line(
                    PostingLine.builder()
                        .accountId(invoice.getApAccountId())
                        .side(EntrySide.CREDIT)
                        .nativeAmountMinor(allocation.getInvoiceMinor())
                        .nativeCurrency(payment.getInvoiceCurrency())
                        .baseAmountMinor(allocation.getBaseMinor())
                        .baseCurrency(payment.getBaseCurrency())
                        .rateVersionId(payment.getRateVersionId())
                        .rateValue(payment.getRateValue())
                        .build())
                .build());

    long outstandingAfter = Math.addExact(outstandingBefore, allocation.getInvoiceMinor());
    refund.setOutcome(RefundOutcome.APPLIED);
    refund.setInvoiceAmountMinor(allocation.getInvoiceMinor());
    refund.setBaseAmountMinor(allocation.getBaseMinor());
    refund.setRateVersionId(payment.getRateVersionId());
    refund.setRateValue(payment.getRateValue());
    refund.setJournalId(journal.getId());
    refund.setInvoiceOutstandingMinor(outstandingAfter);
    refund.setRefundablePaymentMinor(
        Math.subtractExact(refundablePrincipal, attempt.getAmountMinor()));
    refund.setCorrelationId(journal.getCorrelationId());
    Refund saved = refundRepository.saveAndFlush(refund);
    invoiceSettlementService.reopen(invoice, now);

    recordAuditEventCommand.execute(
        RecordAuditEventCommandData.builder()
            .action("REFUND_APPLIED")
            .targetType("Refund")
            .targetId(saved.getId())
            .correlationId(saved.getCorrelationId())
            .metadata(
                Map.of(
                    "paymentId", saved.getPaymentId(),
                    "invoiceId", saved.getInvoiceId(),
                    "journalId", saved.getJournalId(),
                    "paymentAmountMinor", saved.getPaymentAmountMinor(),
                    "invoiceAmountMinor", saved.getInvoiceAmountMinor(),
                    "reason", saved.getReason()))
            .build());
    return new RefundResult(saved, false);
  }

  private RefundResult replay(Refund refund, RefundAttempt attempt) {
    if (!refund.getPayloadFingerprint().equals(attempt.getPayloadFingerprint())) {
      throw new RefundIdempotencyConflictException();
    }
    return new RefundResult(refund, true);
  }

  private RefundResult reject(
      Refund refund, RefundRejectionCode code, long outstandingInvoice, long refundablePrincipal) {
    refund.setOutcome(RefundOutcome.REJECTED);
    refund.setRejectionCode(code);
    refund.setInvoiceOutstandingMinor(outstandingInvoice);
    refund.setRefundablePaymentMinor(refundablePrincipal);
    refund.setCorrelationId(idGenerator.newId());
    Refund saved = refundRepository.saveAndFlush(refund);
    recordAuditEventCommand.execute(
        RecordAuditEventCommandData.builder()
            .action("REFUND_REJECTED")
            .targetType("Refund")
            .targetId(saved.getId())
            .correlationId(saved.getCorrelationId())
            .metadata(
                Map.of(
                    "paymentId", saved.getPaymentId(),
                    "invoiceId", saved.getInvoiceId(),
                    "rejectionCode", saved.getRejectionCode().name(),
                    "paymentAmountMinor", saved.getPaymentAmountMinor()))
            .build());
    return new RefundResult(saved, false);
  }
}
