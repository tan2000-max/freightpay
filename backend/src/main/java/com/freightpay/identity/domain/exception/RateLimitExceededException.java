package com.freightpay.identity.domain.exception;

public class RateLimitExceededException extends RuntimeException {

  public RateLimitExceededException() {
    super("Too many requests");
  }
}
