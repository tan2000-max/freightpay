package com.freightpay.common.infra.graphql;

import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

@Controller
public class HealthGraphqlController {

  @QueryMapping
  public String health() {
    return "ok";
  }
}
