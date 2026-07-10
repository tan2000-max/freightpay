package com.freightpay.common.config;

import com.freightpay.common.idgen.IdGenerator;
import com.freightpay.common.idgen.impl.SnowflakeIdGenerator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class IdConfiguration {

  @Bean
  IdGenerator<Long> idGenerator() {
    return new SnowflakeIdGenerator();
  }
}
