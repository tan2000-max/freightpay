package com.freightpay.ledger.domain.exception;

public class JournalNotFoundException extends RuntimeException {

  public JournalNotFoundException(Long journalId) {
    super("Journal " + journalId + " was not found");
  }
}
