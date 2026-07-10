package com.freightpay.ledger.domain.exception;

public class JournalConflictException extends RuntimeException {

  public JournalConflictException(String message) {
    super(message);
  }
}
