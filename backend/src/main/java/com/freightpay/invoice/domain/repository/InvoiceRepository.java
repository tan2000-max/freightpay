package com.freightpay.invoice.domain.repository;

import com.freightpay.common.repository.FreightPayRepository;
import com.freightpay.invoice.domain.entity.Invoice;
import com.freightpay.invoice.domain.entity.InvoiceState;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InvoiceRepository extends FreightPayRepository<Invoice, Long> {

  List<Invoice> findByOrderByIdAsc(Pageable pageable);

  List<Invoice> findByIdGreaterThanOrderByIdAsc(Long invoiceId, Pageable pageable);

  List<Invoice> findByStateOrderByIdAsc(InvoiceState state, Pageable pageable);

  List<Invoice> findByStateAndIdGreaterThanOrderByIdAsc(
      InvoiceState state, Long invoiceId, Pageable pageable);

  List<Invoice> findByStateAndDueDateGreaterThanEqualOrderByIdAsc(
      InvoiceState state, LocalDate dueDate, Pageable pageable);

  List<Invoice> findByStateAndDueDateGreaterThanEqualAndIdGreaterThanOrderByIdAsc(
      InvoiceState state, LocalDate dueDate, Long invoiceId, Pageable pageable);

  List<Invoice> findByStateAndDueDateBeforeOrderByIdAsc(
      InvoiceState state, LocalDate dueDate, Pageable pageable);

  List<Invoice> findByStateAndDueDateBeforeAndIdGreaterThanOrderByIdAsc(
      InvoiceState state, LocalDate dueDate, Long invoiceId, Pageable pageable);

  boolean existsByVendorIdAndInvoiceNumberNormalized(Long vendorId, String invoiceNumberNormalized);

  boolean existsByVendorIdAndInvoiceNumberNormalizedAndIdNot(
      Long vendorId, String invoiceNumberNormalized, Long invoiceId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select invoice from Invoice invoice where invoice.id = :invoiceId")
  Optional<Invoice> findLockedById(@Param("invoiceId") Long invoiceId);
}
