package com.freightpay.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.freightpay.invoice.domain.entity.InvoiceState;
import com.freightpay.invoice.domain.repository.InvoiceRepository;
import com.freightpay.payment.domain.command.ApplyPaymentCommand;
import com.freightpay.payment.domain.dto.PaymentResult;
import com.freightpay.payment.domain.entity.PaymentOutcome;
import com.freightpay.payment.domain.entity.PaymentRejectionCode;
import com.freightpay.payment.domain.exception.PaymentIdempotencyConflictException;
import com.freightpay.payment.domain.repository.PaymentApplicationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class PaymentServiceIntegrationTest extends PaymentIntegrationTestSupport {

  @Autowired private ApplyPaymentCommand applyPaymentCommand;
  @Autowired private InvoiceRepository invoiceRepository;
  @Autowired private PaymentApplicationRepository paymentApplicationRepository;

  @Test
  void appliesPartialAndExactFinalPaymentUsingTheInvoiceRate() {
    PaymentResult first = apply(payment("pay-8000", 8_000));
    assertThat(first.getPayment().getOutcome()).isEqualTo(PaymentOutcome.APPLIED);
    assertThat(first.getPayment().getAppliedInvoiceAmountMinor()).isEqualTo(10_800);
    assertThat(first.getPayment().getBaseAmountMinor()).isEqualTo(8_000);
    assertThat(first.getOutstandingInvoiceMinor()).isEqualTo(2_700);
    assertThat(first.isReplayed()).isFalse();

    PaymentResult finalPayment = apply(payment("pay-2000", 2_000));
    assertThat(finalPayment.getPayment().getAppliedInvoiceAmountMinor()).isEqualTo(2_700);
    assertThat(finalPayment.getOutstandingInvoiceMinor()).isZero();
    assertThat(
            commandExecutor.executeWithinTenant(
                operator(), () -> invoiceRepository.findById(sentInvoice.getId()).orElseThrow()))
        .extracting(invoice -> invoice.getState())
        .isEqualTo(InvoiceState.PAID);
    assertThat(
            commandExecutor.executeWithinTenant(
                operator(),
                () ->
                    paymentApplicationRepository.findByInvoiceIdOrderByCreatedAtAsc(
                        sentInvoice.getId())))
        .hasSize(2);
  }

  @Test
  void identicalRetryReplaysButChangedPayloadConflicts() {
    PaymentResult original = apply(payment("pay-retry", 4_000));
    PaymentResult replay = apply(payment("pay-retry", 4_000));

    assertThat(replay.isReplayed()).isTrue();
    assertThat(replay.getPayment().getId()).isEqualTo(original.getPayment().getId());
    assertThatThrownBy(() -> apply(payment("pay-retry", 4_001)))
        .isInstanceOf(PaymentIdempotencyConflictException.class);
    assertThat(
            commandExecutor.executeWithinTenant(
                operator(),
                () ->
                    paymentApplicationRepository.findByInvoiceIdOrderByCreatedAtAsc(
                        sentInvoice.getId())))
        .hasSize(1);
  }

  @Test
  void overpaymentIsRejectedInFullAndBecomesAReplayableOutcome() {
    PaymentResult rejected = apply(payment("pay-over", 10_001));

    assertThat(rejected.getPayment().getOutcome()).isEqualTo(PaymentOutcome.REJECTED);
    assertThat(rejected.getPayment().getRejectionCode())
        .isEqualTo(PaymentRejectionCode.OVERPAYMENT);
    assertThat(rejected.getOutstandingInvoiceMinor()).isEqualTo(13_500);
    assertThat(apply(payment("pay-over", 10_001)).isReplayed()).isTrue();
    assertThat(
            commandExecutor.executeWithinTenant(
                operator(),
                () ->
                    paymentApplicationRepository.findByInvoiceIdOrderByCreatedAtAsc(
                        sentInvoice.getId())))
        .isEmpty();
  }

  private PaymentResult apply(ApplyPaymentCommand.ApplyPaymentCommandData data) {
    return commandExecutor.executeWithinTenant(operator(), () -> applyPaymentCommand.execute(data));
  }
}
