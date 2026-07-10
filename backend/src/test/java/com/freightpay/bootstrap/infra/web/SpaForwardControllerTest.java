package com.freightpay.bootstrap.infra.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class SpaForwardControllerTest {

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc = MockMvcBuilders.standaloneSetup(new SpaForwardController()).build();
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "/",
        "/invoices",
        "/invoices/123",
        "/payments",
        "/refunds",
        "/ledger",
        "/vendors",
        "/accounts",
        "/exchange-rates",
        "/audit"
      })
  void knownReactRouteForwardsToIndex(String route) throws Exception {
    mockMvc.perform(get(route)).andExpect(status().isOk()).andExpect(forwardedUrl("/index.html"));
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "/graphql",
        "/auth/login",
        "/webhooks/payments",
        "/actuator/health",
        "/assets/missing.js",
        "/invoices/not-a-long"
      })
  void apiAndUnknownRoutesAreNotHandledByTheSpaController(String route) throws Exception {
    mockMvc.perform(get(route)).andExpect(status().isNotFound());
  }

  @Test
  void nestedUnknownRouteIsNotHandledByTheSpaController() throws Exception {
    mockMvc.perform(get("/vendors/123")).andExpect(status().isNotFound());
  }
}
