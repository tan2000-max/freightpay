package com.freightpay.invoice.domain.query;

import com.freightpay.common.multitenant.TenantContextThreadLocal;
import com.freightpay.common.pagination.CursorCodec;
import com.freightpay.common.pagination.CursorConnection;
import com.freightpay.identity.domain.entity.Tenant;
import com.freightpay.identity.domain.exception.ForbiddenException;
import com.freightpay.identity.domain.repository.TenantRepository;
import com.freightpay.invoice.domain.entity.Invoice;
import com.freightpay.invoice.domain.entity.InvoiceLine;
import com.freightpay.invoice.domain.entity.InvoiceState;
import com.freightpay.invoice.domain.entity.InvoiceViewStatus;
import com.freightpay.invoice.domain.exception.InvoiceNotFoundException;
import com.freightpay.invoice.domain.repository.InvoiceLineRepository;
import com.freightpay.invoice.domain.repository.InvoiceRepository;
import com.freightpay.invoice.domain.service.InvoiceStatusPolicy;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class InvoiceQueryService {

  private static final int DEFAULT_PAGE_SIZE = 25;
  private static final int MAX_PAGE_SIZE = 100;

  private final InvoiceRepository invoiceRepository;
  private final InvoiceLineRepository invoiceLineRepository;
  private final TenantRepository tenantRepository;
  private final Clock clock;

  @Transactional(readOnly = true)
  public Invoice find(Long invoiceId) {
    return invoiceRepository
        .findById(invoiceId)
        .orElseThrow(() -> new InvoiceNotFoundException(invoiceId));
  }

  @Transactional(readOnly = true)
  public List<InvoiceLine> lines(Long invoiceId) {
    return invoiceLineRepository.findByInvoiceIdOrderBySequenceAsc(invoiceId);
  }

  @Transactional(readOnly = true)
  public InvoiceViewStatus status(Invoice invoice) {
    return InvoiceStatusPolicy.viewStatus(invoice.getState(), invoice.getDueDate(), tenantToday());
  }

  @Transactional(readOnly = true)
  public CursorConnection<Invoice> list(Integer first, String after, InvoiceViewStatus status) {
    int requestedSize = first == null ? DEFAULT_PAGE_SIZE : first;
    if (requestedSize < 1 || requestedSize > MAX_PAGE_SIZE) {
      throw new IllegalArgumentException("Page size must be between 1 and 100");
    }
    Long afterId = after == null ? null : CursorCodec.decode(after);
    PageRequest pageRequest = PageRequest.of(0, requestedSize + 1);
    List<Invoice> invoices;
    if (status == null) {
      invoices =
          afterId == null
              ? invoiceRepository.findByOrderByIdAsc(pageRequest)
              : invoiceRepository.findByIdGreaterThanOrderByIdAsc(afterId, pageRequest);
    } else if (status == InvoiceViewStatus.SENT) {
      LocalDate today = tenantToday();
      invoices =
          afterId == null
              ? invoiceRepository.findByStateAndDueDateGreaterThanEqualOrderByIdAsc(
                  InvoiceState.SENT, today, pageRequest)
              : invoiceRepository.findByStateAndDueDateGreaterThanEqualAndIdGreaterThanOrderByIdAsc(
                  InvoiceState.SENT, today, afterId, pageRequest);
    } else if (status == InvoiceViewStatus.OVERDUE) {
      LocalDate today = tenantToday();
      invoices =
          afterId == null
              ? invoiceRepository.findByStateAndDueDateBeforeOrderByIdAsc(
                  InvoiceState.SENT, today, pageRequest)
              : invoiceRepository.findByStateAndDueDateBeforeAndIdGreaterThanOrderByIdAsc(
                  InvoiceState.SENT, today, afterId, pageRequest);
    } else {
      InvoiceState state = InvoiceState.valueOf(status.name());
      invoices =
          afterId == null
              ? invoiceRepository.findByStateOrderByIdAsc(state, pageRequest)
              : invoiceRepository.findByStateAndIdGreaterThanOrderByIdAsc(
                  state, afterId, pageRequest);
    }
    return CursorConnection.from(invoices, requestedSize, Invoice::getId);
  }

  private LocalDate tenantToday() {
    Long tenantId = TenantContextThreadLocal.requireTenantContext().getTenantId();
    Tenant tenant =
        tenantRepository
            .findById(tenantId)
            .filter(Tenant::isActive)
            .orElseThrow(() -> new ForbiddenException("Tenant is not active"));
    return LocalDate.now(clock.withZone(ZoneId.of(tenant.getTimeZone())));
  }
}
