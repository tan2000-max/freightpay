package com.freightpay.payment.domain.service;

import com.freightpay.payment.domain.entity.Payment;
import com.freightpay.payment.domain.exception.PaymentNotFoundException;
import com.freightpay.payment.domain.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class PaymentRefundService {

  private final PaymentRepository paymentRepository;

  @Transactional
  public Payment lock(Long paymentId) {
    return paymentRepository
        .findLockedById(paymentId)
        .orElseThrow(() -> new PaymentNotFoundException(paymentId));
  }
}
