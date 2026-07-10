package com.freightpay.invoice.domain.service;

import com.freightpay.account.domain.service.AccountService;
import com.freightpay.common.idgen.IdGenerator;
import com.freightpay.common.text.TextNormalizer;
import com.freightpay.invoice.domain.entity.Invoice;
import com.freightpay.invoice.domain.entity.InvoiceLine;
import com.freightpay.invoice.domain.exception.InvoiceConflictException;
import com.freightpay.invoice.domain.repository.InvoiceLineRepository;
import com.freightpay.invoice.domain.repository.InvoiceRepository;
import com.freightpay.vendor.domain.service.VendorService;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class InvoiceDraftService {

  private final InvoiceRepository invoiceRepository;
  private final InvoiceLineRepository invoiceLineRepository;
  private final VendorService vendorService;
  private final AccountService accountService;
  private final IdGenerator<Long> idGenerator;
  private final Clock clock;

  @Transactional
  public Invoice save(Invoice invoice, InvoiceDraftDetails details) {
    boolean creating = invoice.getCreatedAt() == null;
    if (details == null
        || details.getVendorId() == null
        || details.getInvoiceDate() == null
        || details.getDueDate() == null
        || details.getInvoiceCurrency() == null
        || details.getSettlementCurrency() == null
        || details.getLines() == null
        || details.getLines().isEmpty()) {
      throw new IllegalArgumentException("Invoice header and at least one line are required");
    }
    if (details.getDueDate().isBefore(details.getInvoiceDate())) {
      throw new IllegalArgumentException("Invoice due date cannot precede invoice date");
    }
    vendorService.snapshot(details.getVendorId());

    String invoiceNumber = TextNormalizer.display(details.getInvoiceNumber());
    String normalizedNumber = TextNormalizer.key(details.getInvoiceNumber());
    if (invoiceNumber == null || invoiceNumber.length() > 100) {
      throw new IllegalArgumentException(
          "Invoice number is required and limited to 100 characters");
    }
    boolean duplicate =
        creating
            ? invoiceRepository.existsByVendorIdAndInvoiceNumberNormalized(
                details.getVendorId(), normalizedNumber)
            : invoiceRepository.existsByVendorIdAndInvoiceNumberNormalizedAndIdNot(
                details.getVendorId(), normalizedNumber, invoice.getId());
    if (duplicate) {
      throw new InvoiceConflictException("Invoice number already exists for this vendor");
    }

    long invoiceTotal = 0;
    List<Long> lineTotals = new ArrayList<>(details.getLines().size());
    for (InvoiceLineDetails line : details.getLines()) {
      String description = line == null ? null : TextNormalizer.display(line.getDescription());
      if (description == null || description.length() > 500 || line.getExpenseAccountId() == null) {
        throw new IllegalArgumentException("Every invoice line requires a description and account");
      }
      accountService.requireExpense(line.getExpenseAccountId(), details.getInvoiceCurrency());
      long lineTotal =
          InvoiceLineCalculator.totalMinor(line.getQuantity(), line.getUnitPriceMinor());
      lineTotals.add(lineTotal);
      invoiceTotal = Math.addExact(invoiceTotal, lineTotal);
    }

    Instant now = Instant.now(clock);
    invoice.setVendorId(details.getVendorId());
    invoice.setInvoiceNumber(invoiceNumber);
    invoice.setInvoiceNumberNormalized(normalizedNumber);
    invoice.setInvoiceDate(details.getInvoiceDate());
    invoice.setDueDate(details.getDueDate());
    invoice.setInvoiceCurrency(details.getInvoiceCurrency());
    invoice.setSettlementCurrency(details.getSettlementCurrency());
    invoice.setNotes(TextNormalizer.display(details.getNotes()));
    invoice.setInvoiceTotalMinor(invoiceTotal);
    if (creating) {
      invoice.setCreatedAt(now);
    }
    invoice.setUpdatedAt(now);
    Invoice saved = invoiceRepository.saveAndFlush(invoice);

    if (!creating) {
      invoiceLineRepository.deleteByInvoiceId(saved.getId());
      invoiceLineRepository.flush();
    }
    List<InvoiceLine> lines = new ArrayList<>(details.getLines().size());
    for (int index = 0; index < details.getLines().size(); index++) {
      InvoiceLineDetails detailsLine = details.getLines().get(index);
      InvoiceLine line = new InvoiceLine();
      line.setId(idGenerator.newId());
      line.setInvoiceId(saved.getId());
      line.setSequence(index + 1);
      line.setDescription(TextNormalizer.display(detailsLine.getDescription()));
      line.setQuantity(detailsLine.getQuantity().setScale(4));
      line.setUnitPriceMinor(detailsLine.getUnitPriceMinor());
      line.setLineTotalMinor(lineTotals.get(index));
      line.setExpenseAccountId(detailsLine.getExpenseAccountId());
      line.setCreatedAt(now);
      line.setUpdatedAt(now);
      lines.add(line);
    }
    invoiceLineRepository.saveAllAndFlush(lines);
    return saved;
  }
}
