package com.freightpay.ledger.domain.service;

import com.freightpay.common.money.Currency;
import com.freightpay.ledger.domain.entity.JournalType;
import java.time.LocalDate;
import java.util.List;
import lombok.Builder;
import lombok.Singular;
import lombok.Value;

@Builder
@Value
public class PostingDraft {
  JournalType journalType;
  String businessReference;
  String clientReference;
  String payloadFingerprint;
  LocalDate effectiveDate;
  String description;
  Currency baseCurrency;
  @Singular List<PostingLine> lines;
}
