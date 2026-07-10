package com.freightpay.payment.domain.entity;

public enum PaymentRejectionCode {
  OVERPAYMENT,
  AMOUNT_BELOW_MINIMUM_EFFECT,
  CURRENCY_MISMATCH,
  SOURCE_ACCOUNT_INVALID,
  INVOICE_NOT_PAYABLE
}
