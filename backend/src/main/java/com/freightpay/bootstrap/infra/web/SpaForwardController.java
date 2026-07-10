package com.freightpay.bootstrap.infra.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class SpaForwardController {

  @GetMapping({
    "/",
    "/invoices",
    "/invoices/{invoiceId:\\d+}",
    "/payments",
    "/refunds",
    "/ledger",
    "/vendors",
    "/accounts",
    "/exchange-rates",
    "/audit"
  })
  public String forward() {
    return "forward:/index.html";
  }
}
