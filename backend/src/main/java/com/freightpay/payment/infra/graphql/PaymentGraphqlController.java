package com.freightpay.payment.infra.graphql;

import com.freightpay.common.pagination.CursorConnection;
import com.freightpay.payment.domain.command.ApplyPaymentCommand;
import com.freightpay.payment.domain.command.ApplyPaymentCommand.ApplyPaymentCommandData;
import com.freightpay.payment.domain.dto.PaymentResult;
import com.freightpay.payment.domain.entity.Payment;
import com.freightpay.payment.domain.query.PaymentQueryService;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

@Controller
@RequiredArgsConstructor
public class PaymentGraphqlController {

  private final PaymentQueryService paymentQueryService;
  private final ApplyPaymentCommand applyPaymentCommand;

  @QueryMapping
  public CursorConnection<Payment> payments(
      @Argument Integer first, @Argument String after, @Argument Long invoiceId) {
    return paymentQueryService.list(first, after, invoiceId);
  }

  @QueryMapping
  public Payment payment(@Argument Long id) {
    return paymentQueryService.find(id);
  }

  @MutationMapping
  public PaymentPayload applyPayment(@Argument("input") ApplyPaymentCommandData data) {
    PaymentResult result = applyPaymentCommand.execute(data);
    return new PaymentPayload(
        result.getPayment(),
        result.getOutstandingInvoiceMinor(),
        result.isReplayed(),
        result.getPayment().getCorrelationId());
  }

  @Value
  public static class PaymentPayload {
    Payment payment;
    long outstandingInvoiceMinor;
    boolean replayed;
    Long correlationId;
  }
}
