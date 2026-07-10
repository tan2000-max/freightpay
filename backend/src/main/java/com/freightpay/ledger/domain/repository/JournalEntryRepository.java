package com.freightpay.ledger.domain.repository;

import com.freightpay.common.repository.FreightPayRepository;
import com.freightpay.ledger.domain.entity.JournalEntry;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface JournalEntryRepository extends FreightPayRepository<JournalEntry, Long> {

  List<JournalEntry> findByJournalIdOrderBySequenceAsc(Long journalId);

  @Query(
      """
      select
        coalesce(sum(case when entry.side = com.freightpay.ledger.domain.entity.EntrySide.DEBIT
          then entry.nativeAmountMinor else 0 end), 0) as nativeDebits,
        coalesce(sum(case when entry.side = com.freightpay.ledger.domain.entity.EntrySide.CREDIT
          then entry.nativeAmountMinor else 0 end), 0) as nativeCredits,
        coalesce(sum(case when entry.side = com.freightpay.ledger.domain.entity.EntrySide.DEBIT
          then entry.baseAmountMinor else 0 end), 0) as baseDebits,
        coalesce(sum(case when entry.side = com.freightpay.ledger.domain.entity.EntrySide.CREDIT
          then entry.baseAmountMinor else 0 end), 0) as baseCredits
      from JournalEntry entry
      where entry.accountId = :accountId
      """)
  JournalEntryTotals aggregateByAccountId(@Param("accountId") Long accountId);
}
