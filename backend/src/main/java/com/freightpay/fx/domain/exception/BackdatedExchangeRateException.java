package com.freightpay.fx.domain.exception;

public class BackdatedExchangeRateException extends RuntimeException {

  public BackdatedExchangeRateException() {
    super("Exchange-rate versions must be created in chronological order");
  }
}
