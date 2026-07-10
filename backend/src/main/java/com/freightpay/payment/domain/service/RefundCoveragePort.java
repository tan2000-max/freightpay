package com.freightpay.payment.domain.service;

public interface RefundCoveragePort {

  RefundCoverage forInvoice(Long invoiceId);
}
