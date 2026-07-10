package com.freightpay.identity.domain.exception;

public class RevokedSessionException extends RuntimeException {

  public RevokedSessionException() {
    super("Session is revoked or expired");
  }
}
