package com.freightpay.ledger.domain.repository;

import com.freightpay.common.repository.FreightPayRepository;
import com.freightpay.ledger.domain.entity.Journal;
import com.freightpay.ledger.domain.entity.JournalType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;

public interface JournalRepository extends FreightPayRepository<Journal, Long> {

  boolean existsByJournalTypeAndBusinessReference(
      JournalType journalType, String businessReference);

  Optional<Journal> findByClientReference(String clientReference);

  List<Journal> findByOrderByIdDesc(Pageable pageable);

  List<Journal> findByIdLessThanOrderByIdDesc(Long id, Pageable pageable);
}
