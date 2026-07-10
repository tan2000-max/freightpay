package com.freightpay.refund.domain.service;

import com.freightpay.refund.domain.dto.RefundAttempt;
import com.freightpay.refund.domain.dto.RefundResult;
import com.freightpay.refund.domain.entity.Refund;
import com.freightpay.refund.domain.exception.RefundIdempotencyConflictException;
import com.freightpay.refund.domain.repository.RefundRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class RefundRecoveryService {

  private final RefundRepository refundRepository;

  @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW)
  public RefundResult recover(
      RefundAttempt attempt, DataIntegrityViolationException originalFailure) {
    Refund refund =
        refundRepository
            .findByProviderAndProviderRefundId(attempt.getProvider(), attempt.getProviderRefundId())
            .orElseThrow(() -> originalFailure);
    if (!refund.getPayloadFingerprint().equals(attempt.getPayloadFingerprint())) {
      throw new RefundIdempotencyConflictException();
    }
    return new RefundResult(refund, true);
  }
}
