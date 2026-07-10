package com.freightpay.refund.domain.service;

import com.freightpay.refund.domain.dto.RefundAttempt;
import com.freightpay.refund.domain.dto.RefundResult;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class RefundService {

  private final RefundProcessingTransaction refundProcessingTransaction;
  private final RefundRecoveryService refundRecoveryService;

  public RefundResult create(RefundAttempt attempt) {
    try {
      return refundProcessingTransaction.create(attempt);
    } catch (DataIntegrityViolationException exception) {
      return refundRecoveryService.recover(attempt, exception);
    }
  }
}
