package com.freightpay.ledger.domain.exception;

public class IdempotencyConflictException extends RuntimeException {

  public IdempotencyConflictException() {
    super("Client reference was already used with a different payload");
  }
}
