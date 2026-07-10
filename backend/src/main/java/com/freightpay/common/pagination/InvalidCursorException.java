package com.freightpay.common.pagination;

public class InvalidCursorException extends IllegalArgumentException {

  public InvalidCursorException() {
    super("Cursor is invalid");
  }
}
