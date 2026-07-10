package com.freightpay.payment.domain.service;

import com.freightpay.payment.domain.dto.PaymentAttempt;
import com.freightpay.payment.domain.dto.PaymentResult;
import com.freightpay.payment.domain.entity.Payment;
import com.freightpay.payment.domain.exception.PaymentIdempotencyConflictException;
import com.freightpay.payment.domain.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class PaymentRecoveryService {

  private final PaymentRepository paymentRepository;

  @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW)
  public PaymentResult recover(
      PaymentAttempt attempt, DataIntegrityViolationException originalFailure) {
    Payment payment =
        paymentRepository
            .findByProviderAndProviderPaymentId(
                attempt.getProvider(), attempt.getProviderPaymentId())
            .orElseThrow(() -> originalFailure);
    if (!payment.getPayloadFingerprint().equals(attempt.getPayloadFingerprint())) {
      throw new PaymentIdempotencyConflictException();
    }
    return new PaymentResult(payment, true);
  }
}
