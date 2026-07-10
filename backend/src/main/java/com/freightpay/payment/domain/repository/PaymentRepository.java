package com.freightpay.payment.domain.repository;

import com.freightpay.common.repository.FreightPayRepository;
import com.freightpay.payment.domain.entity.Payment;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentRepository extends FreightPayRepository<Payment, Long> {

  List<Payment> findByOrderByIdDesc(Pageable pageable);

  List<Payment> findByIdLessThanOrderByIdDesc(Long paymentId, Pageable pageable);

  List<Payment> findByInvoiceIdOrderByIdDesc(Long invoiceId, Pageable pageable);

  List<Payment> findByInvoiceIdAndIdLessThanOrderByIdDesc(
      Long invoiceId, Long paymentId, Pageable pageable);

  Optional<Payment> findByProviderAndProviderPaymentId(String provider, String providerPaymentId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select payment from Payment payment where payment.id = :paymentId")
  Optional<Payment> findLockedById(@Param("paymentId") Long paymentId);
}
