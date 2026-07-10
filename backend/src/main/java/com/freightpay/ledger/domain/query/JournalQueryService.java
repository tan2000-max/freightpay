package com.freightpay.ledger.domain.query;

import com.freightpay.common.pagination.CursorCodec;
import com.freightpay.common.pagination.CursorConnection;
import com.freightpay.ledger.domain.entity.Journal;
import com.freightpay.ledger.domain.entity.JournalEntry;
import com.freightpay.ledger.domain.exception.JournalNotFoundException;
import com.freightpay.ledger.domain.repository.JournalEntryRepository;
import com.freightpay.ledger.domain.repository.JournalRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class JournalQueryService {

  private static final int DEFAULT_PAGE_SIZE = 25;
  private static final int MAX_PAGE_SIZE = 100;

  private final JournalRepository journalRepository;
  private final JournalEntryRepository journalEntryRepository;

  @Transactional(readOnly = true)
  public Journal find(Long journalId) {
    return journalRepository
        .findById(journalId)
        .orElseThrow(() -> new JournalNotFoundException(journalId));
  }

  @Transactional(readOnly = true)
  public List<JournalEntry> entries(Long journalId) {
    return journalEntryRepository.findByJournalIdOrderBySequenceAsc(journalId);
  }

  @Transactional(readOnly = true)
  public CursorConnection<Journal> list(Integer first, String after) {
    int requestedSize = first == null ? DEFAULT_PAGE_SIZE : first;
    if (requestedSize < 1 || requestedSize > MAX_PAGE_SIZE) {
      throw new IllegalArgumentException("Page size must be between 1 and 100");
    }
    Long afterId = after == null ? null : CursorCodec.decode(after);
    PageRequest pageRequest = PageRequest.of(0, requestedSize + 1);
    List<Journal> journals =
        afterId == null
            ? journalRepository.findByOrderByIdDesc(pageRequest)
            : journalRepository.findByIdLessThanOrderByIdDesc(afterId, pageRequest);
    return CursorConnection.from(journals, requestedSize, Journal::getId);
  }
}
