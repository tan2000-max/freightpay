package com.freightpay.refund;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.freightpay.identity.domain.exception.ForbiddenException;
import com.freightpay.invoice.domain.entity.InvoiceState;
import com.freightpay.invoice.domain.repository.InvoiceRepository;
import com.freightpay.payment.domain.dto.PaymentResult;
import com.freightpay.refund.domain.command.CreateRefundCommand;
import com.freightpay.refund.domain.dto.RefundResult;
import com.freightpay.refund.domain.entity.RefundOutcome;
import com.freightpay.refund.domain.entity.RefundRejectionCode;
import com.freightpay.refund.domain.exception.RefundIdempotencyConflictException;
import com.freightpay.refund.domain.repository.RefundRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class RefundServiceIntegrationTest extends RefundIntegrationTestSupport {

  @Autowired private CreateRefundCommand createRefundCommand;
  @Autowired private InvoiceRepository invoiceRepository;
  @Autowired private RefundRepository refundRepository;

  @Test
  void partialRefundUsesOriginalRateReopensInvoiceAndCanBeExactlyRepaid() {
    RefundResult refund = create(refund("ref-3333", 3_333));

    assertThat(refund.getRefund().getOutcome()).isEqualTo(RefundOutcome.APPLIED);
    assertThat(refund.getRefund().getPaymentAmountMinor()).isEqualTo(3_333);
    assertThat(refund.getRefund().getInvoiceAmountMinor()).isEqualTo(4_500);
    assertThat(refund.getRefund().getBaseAmountMinor()).isEqualTo(3_333);
    assertThat(refund.getRefund().getRateValue()).isEqualByComparingTo("1.350000000000");
    assertThat(refund.getInvoiceOutstandingMinor()).isEqualTo(4_500);
    assertThat(currentInvoice().getState()).isEqualTo(InvoiceState.SENT);

    PaymentResult replacement =
        commandExecutor.executeWithinTenant(
            operator(), () -> applyPaymentCommand.execute(payment("pay-replacement", 3_333)));
    assertThat(replacement.getOutstandingInvoiceMinor()).isZero();
    assertThat(currentInvoice().getState()).isEqualTo(InvoiceState.PAID);
  }

  @Test
  void partialPartitionsReverseOriginalAmountsExactlyAndReplayStably() {
    RefundResult first = create(refund("ref-a", 3_333));
    create(refund("ref-b", 3_333));
    create(refund("ref-c", 3_334));

    var applied =
        commandExecutor.executeWithinTenant(
            admin(),
            () ->
                refundRepository.findByPaymentIdAndOutcomeOrderByCreatedAtAsc(
                    originalPayment.getId(), RefundOutcome.APPLIED));
    assertThat(applied.stream().mapToLong(refund -> refund.getPaymentAmountMinor()).sum())
        .isEqualTo(10_000L);
    assertThat(applied.stream().mapToLong(refund -> refund.getInvoiceAmountMinor()).sum())
        .isEqualTo(13_500L);
    assertThat(applied.stream().mapToLong(refund -> refund.getBaseAmountMinor()).sum())
        .isEqualTo(10_000L);

    assertThat(create(refund("ref-a", 3_333)).isReplayed()).isTrue();
    assertThatThrownBy(() -> create(refund("ref-a", 3_334)))
        .isInstanceOf(RefundIdempotencyConflictException.class);
    assertThat(first.getRefund().getId()).isEqualTo(applied.getFirst().getId());
  }

  @Test
  void excessRefundIsRejectedInFullAndHasNoReversalJournal() {
    RefundResult rejected = create(refund("ref-over", 10_001));

    assertThat(rejected.getRefund().getOutcome()).isEqualTo(RefundOutcome.REJECTED);
    assertThat(rejected.getRefund().getRejectionCode())
        .isEqualTo(RefundRejectionCode.REFUND_EXCEEDS_PAYMENT);
    assertThat(rejected.getInvoiceOutstandingMinor()).isZero();
    assertThat(currentInvoice().getState()).isEqualTo(InvoiceState.PAID);
  }

  @Test
  void historicalReversalAllowsArchivedOriginalCashButOperatorCannotRefund() {
    jdbcClient
        .sql("update account_schema.account set active = false where id = :id")
        .param("id", CASH_USD)
        .update();

    assertThat(create(refund("ref-archived-cash", 1_000)).getRefund().getOutcome())
        .isEqualTo(RefundOutcome.APPLIED);
    assertThatThrownBy(
            () ->
                commandExecutor.executeWithinTenant(
                    operator(), () -> createRefundCommand.execute(refund("ref-forbidden", 500))))
        .isInstanceOf(ForbiddenException.class);
  }

  private RefundResult create(CreateRefundCommand.CreateRefundCommandData data) {
    return commandExecutor.executeWithinTenant(admin(), () -> createRefundCommand.execute(data));
  }

  private com.freightpay.invoice.domain.entity.Invoice currentInvoice() {
    return commandExecutor.executeWithinTenant(
        admin(), () -> invoiceRepository.findById(sentInvoice.getId()).orElseThrow());
  }
}
