package com.freightpay.fx.domain.exception;

import java.time.LocalDate;

public class RateNotFoundException extends RuntimeException {

  public RateNotFoundException(LocalDate effectiveDate) {
    super("No USD/CAD exchange rate is effective on " + effectiveDate);
  }
}
