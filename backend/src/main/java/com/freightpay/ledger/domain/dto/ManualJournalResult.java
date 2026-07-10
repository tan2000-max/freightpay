package com.freightpay.ledger.domain.dto;

import com.freightpay.ledger.domain.entity.Journal;
import lombok.Value;

@Value
public class ManualJournalResult {
  Journal journal;
  Long correlationId;
  boolean replayed;
}
