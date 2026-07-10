package com.freightpay.fx.domain.exception;

public class ExchangeRateConflictException extends RuntimeException {

  public ExchangeRateConflictException(String message) {
    super(message);
  }
}
