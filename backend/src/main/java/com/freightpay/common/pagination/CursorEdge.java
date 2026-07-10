package com.freightpay.common.pagination;

import lombok.Value;

@Value
public class CursorEdge<T> {
  String cursor;
  T node;
}
