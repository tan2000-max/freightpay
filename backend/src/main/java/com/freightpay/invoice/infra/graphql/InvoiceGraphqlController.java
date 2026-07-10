package com.freightpay.invoice.infra.graphql;

import com.freightpay.common.dto.MutationResult;
import com.freightpay.common.pagination.CursorConnection;
import com.freightpay.invoice.domain.command.CreateInvoiceDraftCommand;
import com.freightpay.invoice.domain.command.CreateInvoiceDraftCommand.CreateInvoiceDraftCommandData;
import com.freightpay.invoice.domain.command.SendInvoiceCommand;
import com.freightpay.invoice.domain.command.UpdateInvoiceDraftCommand;
import com.freightpay.invoice.domain.command.UpdateInvoiceDraftCommand.UpdateInvoiceDraftCommandData;
import com.freightpay.invoice.domain.entity.Invoice;
import com.freightpay.invoice.domain.entity.InvoiceLine;
import com.freightpay.invoice.domain.entity.InvoiceViewStatus;
import com.freightpay.invoice.domain.query.InvoiceQueryService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.stereotype.Controller;

@Controller
@RequiredArgsConstructor
public class InvoiceGraphqlController {

  private final InvoiceQueryService invoiceQueryService;
  private final CreateInvoiceDraftCommand createInvoiceDraftCommand;
  private final UpdateInvoiceDraftCommand updateInvoiceDraftCommand;
  private final SendInvoiceCommand sendInvoiceCommand;

  @QueryMapping
  public CursorConnection<Invoice> invoices(
      @Argument Integer first, @Argument String after, @Argument InvoiceViewStatus status) {
    return invoiceQueryService.list(first, after, status);
  }

  @QueryMapping
  public Invoice invoice(@Argument Long id) {
    return invoiceQueryService.find(id);
  }

  @SchemaMapping(typeName = "Invoice")
  public List<InvoiceLine> lines(Invoice invoice) {
    return invoiceQueryService.lines(invoice.getId());
  }

  @SchemaMapping(typeName = "Invoice")
  public InvoiceViewStatus status(Invoice invoice) {
    return invoiceQueryService.status(invoice);
  }

  @MutationMapping
  public InvoicePayload createInvoiceDraft(@Argument("input") CreateInvoiceDraftCommandData data) {
    MutationResult<Invoice> result = createInvoiceDraftCommand.execute(data);
    return new InvoicePayload(result.getValue(), result.getCorrelationId());
  }

  @MutationMapping
  public InvoicePayload updateInvoiceDraft(@Argument("input") UpdateInvoiceDraftCommandData data) {
    MutationResult<Invoice> result = updateInvoiceDraftCommand.execute(data);
    return new InvoicePayload(result.getValue(), result.getCorrelationId());
  }

  @MutationMapping
  public InvoicePayload sendInvoice(@Argument Long id) {
    MutationResult<Invoice> result = sendInvoiceCommand.execute(id);
    return new InvoicePayload(result.getValue(), result.getCorrelationId());
  }

  @Value
  public static class InvoicePayload {
    Invoice invoice;
    Long correlationId;
  }
}
