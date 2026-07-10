package com.freightpay.refund;

import com.freightpay.common.multitenant.TenantContext;
import com.freightpay.payment.PaymentIntegrationTestSupport;
import com.freightpay.payment.domain.command.ApplyPaymentCommand;
import com.freightpay.payment.domain.entity.Payment;
import com.freightpay.refund.domain.command.CreateRefundCommand;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;

public abstract class RefundIntegrationTestSupport extends PaymentIntegrationTestSupport {

  @Autowired protected ApplyPaymentCommand applyPaymentCommand;

  protected Payment originalPayment;

  @BeforeEach
  void applyOriginalPayment() {
    originalPayment =
        commandExecutor
            .executeWithinTenant(
                operator(), () -> applyPaymentCommand.execute(payment("pay-original", 10_000)))
            .getPayment();
  }

  protected CreateRefundCommand.CreateRefundCommandData refund(
      String providerRefundId, long amountMinor) {
    return CreateRefundCommand.CreateRefundCommandData.builder()
        .paymentId(originalPayment.getId())
        .provider("FREIGHTPAY_DEMO")
        .providerRefundId(providerRefundId)
        .amountMinor(amountMinor)
        .reason("Carrier reimbursement")
        .build();
  }

  protected TenantContext admin() {
    return TenantContext.builder()
        .tenantId(TENANT_ID)
        .userId(7007L)
        .membershipId(8008L)
        .roles(Set.of("AP_ADMIN"))
        .build();
  }
}
