package com.freightpay.payment;

import static org.assertj.core.api.Assertions.assertThat;

import com.freightpay.ledger.domain.entity.JournalType;
import com.freightpay.ledger.domain.repository.JournalRepository;
import com.freightpay.payment.domain.command.ApplyPaymentCommand;
import com.freightpay.payment.domain.dto.PaymentResult;
import com.freightpay.payment.domain.entity.PaymentOutcome;
import com.freightpay.payment.domain.repository.PaymentApplicationRepository;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;

class PaymentConcurrencyIntegrationTest extends PaymentIntegrationTestSupport {

  @Autowired private ApplyPaymentCommand applyPaymentCommand;
  @Autowired private JournalRepository journalRepository;
  @Autowired private PaymentApplicationRepository paymentApplicationRepository;

  @Test
  void concurrentPaymentsCannotOverpayTheInvoice() throws Exception {
    CountDownLatch ready = new CountDownLatch(2);
    CountDownLatch start = new CountDownLatch(1);
    try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
      Future<PaymentResult> payment8000 =
          executor.submit(() -> applyTogether(payment("pay-race-a", 8_000), ready, start));
      Future<PaymentResult> payment4000 =
          executor.submit(() -> applyTogether(payment("pay-race-b", 4_000), ready, start));
      ready.await();
      start.countDown();

      List<PaymentResult> results = List.of(payment8000.get(), payment4000.get());
      assertThat(results)
          .extracting(result -> result.getPayment().getOutcome())
          .containsExactlyInAnyOrder(PaymentOutcome.APPLIED, PaymentOutcome.REJECTED);
      assertThat(results)
          .filteredOn(result -> result.getPayment().getOutcome() == PaymentOutcome.APPLIED)
          .extracting(result -> result.getPayment().getSourceAmountMinor())
          .singleElement()
          .isIn(4_000L, 8_000L);
    }

    assertThat(
            commandExecutor.executeWithinTenant(
                operator(),
                () ->
                    paymentApplicationRepository.findByInvoiceIdOrderByCreatedAtAsc(
                        sentInvoice.getId())))
        .hasSize(1);
    assertThat(
            commandExecutor.executeWithinTenant(
                operator(), () -> journalRepository.findByOrderByIdDesc(PageRequest.of(0, 10))))
        .filteredOn(journal -> journal.getJournalType() == JournalType.PAYMENT)
        .hasSize(1);
  }

  @Test
  void concurrentIdenticalPaymentIdentityCreatesOneEffect() throws Exception {
    CountDownLatch ready = new CountDownLatch(2);
    CountDownLatch start = new CountDownLatch(1);
    try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
      Future<PaymentResult> first =
          executor.submit(() -> applyTogether(payment("pay-same-race", 4_000), ready, start));
      Future<PaymentResult> second =
          executor.submit(() -> applyTogether(payment("pay-same-race", 4_000), ready, start));
      ready.await();
      start.countDown();

      List<PaymentResult> results = List.of(first.get(), second.get());
      assertThat(results)
          .extracting(result -> result.getPayment().getOutcome())
          .containsOnly(PaymentOutcome.APPLIED);
      assertThat(results)
          .extracting(PaymentResult::isReplayed)
          .containsExactlyInAnyOrder(false, true);
      assertThat(results)
          .extracting(result -> result.getPayment().getId())
          .containsOnly(results.getFirst().getPayment().getId());
    }

    assertThat(
            commandExecutor.executeWithinTenant(
                operator(),
                () ->
                    paymentApplicationRepository.findByInvoiceIdOrderByCreatedAtAsc(
                        sentInvoice.getId())))
        .hasSize(1);
  }

  private PaymentResult applyTogether(
      ApplyPaymentCommand.ApplyPaymentCommandData data, CountDownLatch ready, CountDownLatch start)
      throws InterruptedException {
    ready.countDown();
    start.await();
    return commandExecutor.executeWithinTenant(operator(), () -> applyPaymentCommand.execute(data));
  }
}
