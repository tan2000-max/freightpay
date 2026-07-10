package com.freightpay.ledger.domain.repository;

public interface JournalEntryTotals {
  long getNativeDebits();

  long getNativeCredits();

  long getBaseDebits();

  long getBaseCredits();
}
