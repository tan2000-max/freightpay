package com.freightpay.common.dto;

import java.util.UUID;
import lombok.NonNull;
import lombok.Value;

@Value
public class MutationResult<T> {
  @NonNull T value;
  @NonNull UUID correlationId;
}
