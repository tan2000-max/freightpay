package com.freightpay.refund;

import static org.assertj.core.api.Assertions.assertThat;

import com.freightpay.refund.domain.command.CreateRefundCommand;
import com.freightpay.refund.domain.dto.RefundResult;
import com.freightpay.refund.domain.entity.RefundOutcome;
import com.freightpay.refund.domain.repository.RefundRepository;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class RefundConcurrencyIntegrationTest extends RefundIntegrationTestSupport {

  @Autowired private CreateRefundCommand createRefundCommand;
  @Autowired private RefundRepository refundRepository;

  @Test
  void concurrentRefundsCannotExceedTheOriginalPayment() throws Exception {
    CountDownLatch ready = new CountDownLatch(2);
    CountDownLatch start = new CountDownLatch(1);
    try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
      Future<RefundResult> first =
          executor.submit(() -> createTogether(refund("ref-race-a", 7_000), ready, start));
      Future<RefundResult> second =
          executor.submit(() -> createTogether(refund("ref-race-b", 7_000), ready, start));
      ready.await();
      start.countDown();

      assertThat(List.of(first.get(), second.get()))
          .extracting(result -> result.getRefund().getOutcome())
          .containsExactlyInAnyOrder(RefundOutcome.APPLIED, RefundOutcome.REJECTED);
    }

    var applied =
        commandExecutor.executeWithinTenant(
            admin(),
            () ->
                refundRepository.findByPaymentIdAndOutcomeOrderByCreatedAtAsc(
                    originalPayment.getId(), RefundOutcome.APPLIED));
    assertThat(applied.stream().mapToLong(refund -> refund.getPaymentAmountMinor()).sum())
        .isEqualTo(7_000L);
  }

  private RefundResult createTogether(
      CreateRefundCommand.CreateRefundCommandData data, CountDownLatch ready, CountDownLatch start)
      throws InterruptedException {
    ready.countDown();
    start.await();
    return commandExecutor.executeWithinTenant(admin(), () -> createRefundCommand.execute(data));
  }
}
