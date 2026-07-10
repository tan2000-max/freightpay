package com.freightpay.account.domain.exception;

public class AccountNotPostableException extends IllegalStateException {

  public AccountNotPostableException(String message) {
    super(message);
  }
}
