package com.freightpay.refund.infra.graphql;

import com.freightpay.common.pagination.CursorConnection;
import com.freightpay.refund.domain.command.CreateRefundCommand;
import com.freightpay.refund.domain.command.CreateRefundCommand.CreateRefundCommandData;
import com.freightpay.refund.domain.dto.RefundResult;
import com.freightpay.refund.domain.entity.Refund;
import com.freightpay.refund.domain.query.RefundQueryService;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

@Controller
@RequiredArgsConstructor
public class RefundGraphqlController {

  private final RefundQueryService refundQueryService;
  private final CreateRefundCommand createRefundCommand;

  @QueryMapping
  public CursorConnection<Refund> refunds(
      @Argument Integer first,
      @Argument String after,
      @Argument Long paymentId,
      @Argument Long invoiceId) {
    return refundQueryService.list(first, after, paymentId, invoiceId);
  }

  @QueryMapping
  public Refund refund(@Argument Long id) {
    return refundQueryService.find(id);
  }

  @MutationMapping
  public RefundPayload createRefund(@Argument("input") CreateRefundCommandData data) {
    RefundResult result = createRefundCommand.execute(data);
    return new RefundPayload(
        result.getRefund(),
        result.getInvoiceOutstandingMinor(),
        result.isReplayed(),
        result.getRefund().getCorrelationId());
  }

  @Value
  public static class RefundPayload {
    Refund refund;
    long invoiceOutstandingMinor;
    boolean replayed;
    Long correlationId;
  }
}
