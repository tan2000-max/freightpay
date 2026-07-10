package com.freightpay.ledger.domain.exception;

public class UnbalancedJournalException extends IllegalArgumentException {

  public UnbalancedJournalException() {
    super("Base-currency debits must equal base-currency credits");
  }
}
