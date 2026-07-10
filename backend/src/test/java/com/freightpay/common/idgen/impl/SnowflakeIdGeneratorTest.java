package com.freightpay.common.idgen.impl;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SnowflakeIdGeneratorTest {

  @Test
  void generatesPositiveMonotonicUniqueLongIds() {
    SnowflakeIdGenerator generator = new SnowflakeIdGenerator(7);
    Set<Long> ids = new HashSet<>();
    long previous = 0;

    for (int index = 0; index < 10_000; index++) {
      long id = generator.newId();
      assertThat(id).isPositive().isGreaterThan(previous);
      ids.add(id);
      previous = id;
    }

    assertThat(ids).hasSize(10_000);
  }
}
