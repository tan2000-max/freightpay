package com.freightpay.common.pagination;

import java.nio.ByteBuffer;
import java.util.Base64;

public final class CursorCodec {

  private CursorCodec() {}

  public static String encode(Long id) {
    ByteBuffer bytes = ByteBuffer.allocate(Long.BYTES);
    bytes.putLong(id);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes.array());
  }

  public static Long decode(String cursor) {
    try {
      byte[] bytes = Base64.getUrlDecoder().decode(cursor);
      if (bytes.length != Long.BYTES) {
        throw new InvalidCursorException();
      }
      return ByteBuffer.wrap(bytes).getLong();
    } catch (IllegalArgumentException exception) {
      if (exception instanceof InvalidCursorException invalidCursorException) {
        throw invalidCursorException;
      }
      throw new InvalidCursorException();
    }
  }
}
