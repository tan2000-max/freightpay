package com.freightpay.dashboard.domain.query;

import com.freightpay.common.money.Currency;
import com.freightpay.common.multitenant.TenantContextThreadLocal;
import com.freightpay.dashboard.domain.dto.CurrencyExposure;
import com.freightpay.dashboard.domain.dto.DashboardSummary;
import com.freightpay.dashboard.domain.dto.PriorityInvoice;
import com.freightpay.identity.domain.entity.Tenant;
import com.freightpay.identity.domain.exception.ForbiddenException;
import com.freightpay.identity.domain.repository.TenantRepository;
import com.freightpay.invoice.domain.entity.Invoice;
import com.freightpay.invoice.domain.entity.InvoiceState;
import com.freightpay.invoice.domain.entity.InvoiceViewStatus;
import com.freightpay.invoice.domain.repository.InvoiceRepository;
import com.freightpay.invoice.domain.service.InvoiceStatusPolicy;
import com.freightpay.payment.domain.entity.PaymentApplication;
import com.freightpay.payment.domain.entity.PaymentOutcome;
import com.freightpay.payment.domain.repository.PaymentApplicationRepository;
import com.freightpay.payment.domain.repository.PaymentRepository;
import com.freightpay.refund.domain.entity.Refund;
import com.freightpay.refund.domain.entity.RefundOutcome;
import com.freightpay.refund.domain.repository.RefundRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class DashboardQueryService {

  private static final int MAX_DASHBOARD_ROWS = 1_000;

  private final InvoiceRepository invoiceRepository;
  private final PaymentRepository paymentRepository;
  private final PaymentApplicationRepository paymentApplicationRepository;
  private final RefundRepository refundRepository;
  private final TenantRepository tenantRepository;
  private final Clock clock;

  @Transactional(readOnly = true)
  public DashboardSummary summary() {
    Long tenantId = TenantContextThreadLocal.requireTenantContext().getTenantId();
    Tenant tenant =
        tenantRepository
            .findById(tenantId)
            .filter(Tenant::isActive)
            .orElseThrow(() -> new ForbiddenException("Tenant is not active"));
    Currency baseCurrency = Currency.valueOf(tenant.getBaseCurrency());
    LocalDate today = LocalDate.now(clock.withZone(ZoneId.of(tenant.getTimeZone())));
    List<Invoice> invoices =
        invoiceRepository.findByOrderByIdAsc(PageRequest.of(0, MAX_DASHBOARD_ROWS));
    List<Long> invoiceIds = invoices.stream().map(Invoice::getId).toList();
    Map<Long, long[]> paidByInvoice = new HashMap<>();
    Map<Long, long[]> refundedByInvoice = new HashMap<>();
    if (!invoiceIds.isEmpty()) {
      for (PaymentApplication application :
          paymentApplicationRepository.findByInvoiceIdInOrderByCreatedAtAsc(invoiceIds)) {
        long[] coverage =
            paidByInvoice.computeIfAbsent(application.getInvoiceId(), ignored -> new long[2]);
        coverage[0] = Math.addExact(coverage[0], application.getInvoiceAmountMinor());
        coverage[1] = Math.addExact(coverage[1], application.getBaseAmountMinor());
      }
      for (Refund refund :
          refundRepository.findByInvoiceIdInAndOutcomeOrderByCreatedAtAsc(
              invoiceIds, RefundOutcome.APPLIED)) {
        long[] coverage =
            refundedByInvoice.computeIfAbsent(refund.getInvoiceId(), ignored -> new long[2]);
        coverage[0] = Math.addExact(coverage[0], refund.getInvoiceAmountMinor());
        coverage[1] = Math.addExact(coverage[1], refund.getBaseAmountMinor());
      }
    }

    long openCount = 0;
    long overdueCount = 0;
    long dueSoonCount = 0;
    long outstandingBase = 0;
    Map<Currency, Long> exposureByCurrency = new EnumMap<>(Currency.class);
    List<PriorityInvoice> priorityInvoices = new ArrayList<>();
    for (Invoice invoice : invoices) {
      if (invoice.getState() == InvoiceState.DRAFT) {
        continue;
      }
      long[] paid = paidByInvoice.getOrDefault(invoice.getId(), new long[2]);
      long[] refunded = refundedByInvoice.getOrDefault(invoice.getId(), new long[2]);
      long netInvoice = Math.subtractExact(paid[0], refunded[0]);
      long netBase = Math.subtractExact(paid[1], refunded[1]);
      long invoiceOutstanding = Math.subtractExact(invoice.getInvoiceTotalMinor(), netInvoice);
      long baseOutstanding = Math.subtractExact(invoice.getBaseTotalMinor(), netBase);
      if (invoiceOutstanding == 0) {
        continue;
      }
      openCount++;
      outstandingBase = Math.addExact(outstandingBase, baseOutstanding);
      exposureByCurrency.merge(invoice.getInvoiceCurrency(), invoiceOutstanding, Math::addExact);
      InvoiceViewStatus status =
          InvoiceStatusPolicy.viewStatus(invoice.getState(), invoice.getDueDate(), today);
      if (status == InvoiceViewStatus.OVERDUE) {
        overdueCount++;
      } else if (!invoice.getDueDate().isAfter(today.plusDays(7))) {
        dueSoonCount++;
      }
      priorityInvoices.add(
          PriorityInvoice.builder()
              .invoiceId(invoice.getId())
              .invoiceNumber(invoice.getInvoiceNumber())
              .vendorName(invoice.getVendorNameSnapshot())
              .status(status)
              .dueDate(invoice.getDueDate())
              .outstandingMinor(invoiceOutstanding)
              .currency(invoice.getInvoiceCurrency())
              .build());
    }
    priorityInvoices.sort(
        Comparator.comparing(
                (PriorityInvoice invoice) ->
                    invoice.getStatus() == InvoiceViewStatus.OVERDUE ? 0 : 1)
            .thenComparing(PriorityInvoice::getDueDate)
            .thenComparing(PriorityInvoice::getInvoiceId));

    long paymentCount =
        paymentRepository.findByOrderByIdDesc(PageRequest.of(0, MAX_DASHBOARD_ROWS)).stream()
            .filter(payment -> payment.getOutcome() == PaymentOutcome.APPLIED)
            .count();
    long refundCount =
        refundRepository.findByOrderByIdDesc(PageRequest.of(0, MAX_DASHBOARD_ROWS)).stream()
            .filter(refund -> refund.getOutcome() == RefundOutcome.APPLIED)
            .count();
    List<CurrencyExposure> exposures =
        exposureByCurrency.entrySet().stream()
            .map(entry -> new CurrencyExposure(entry.getKey(), entry.getValue()))
            .toList();
    return DashboardSummary.builder()
        .openInvoiceCount(openCount)
        .overdueInvoiceCount(overdueCount)
        .dueSoonInvoiceCount(dueSoonCount)
        .outstandingBaseMinor(outstandingBase)
        .baseCurrency(baseCurrency)
        .appliedPaymentCount(paymentCount)
        .appliedRefundCount(refundCount)
        .exposures(exposures)
        .priorityInvoices(priorityInvoices.stream().limit(5).toList())
        .build();
  }
}
