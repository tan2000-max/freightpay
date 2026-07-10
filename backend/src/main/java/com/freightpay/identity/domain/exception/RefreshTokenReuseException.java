package com.freightpay.identity.domain.exception;

public class RefreshTokenReuseException extends RuntimeException {

  public RefreshTokenReuseException() {
    super("Refresh token reuse detected");
  }
}
