package com.freightpay.payment.domain.service;

import com.freightpay.payment.domain.dto.PaymentAttempt;
import com.freightpay.payment.domain.dto.PaymentResult;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class PaymentService {

  private final PaymentProcessingTransaction paymentProcessingTransaction;
  private final PaymentRecoveryService paymentRecoveryService;

  public PaymentResult apply(PaymentAttempt attempt) {
    try {
      return paymentProcessingTransaction.apply(attempt);
    } catch (DataIntegrityViolationException exception) {
      return paymentRecoveryService.recover(attempt, exception);
    }
  }
}
