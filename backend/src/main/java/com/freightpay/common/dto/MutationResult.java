package com.freightpay.common.dto;

import lombok.Value;

@Value
public class MutationResult<T> {
  T value;
  Long correlationId;
}
