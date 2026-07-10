package com.freightpay;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class FreightPayApplicationTest {

  @Test
  void applicationClassExists() {
    assertThat(FreightPayApplication.class.getPackageName()).isEqualTo("com.freightpay");
  }
}
