package com.freightpay.payment.domain.command;

import com.freightpay.common.money.Currency;
import com.freightpay.common.multitenant.TenantContext;
import com.freightpay.common.multitenant.TenantContextThreadLocal;
import com.freightpay.common.validation.CommandValidator;
import com.freightpay.identity.domain.exception.ForbiddenException;
import com.freightpay.payment.domain.dto.PaymentAttempt;
import com.freightpay.payment.domain.dto.PaymentResult;
import com.freightpay.payment.domain.service.PaymentAttemptFactory;
import com.freightpay.payment.domain.service.PaymentService;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import lombok.Builder;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ApplyPaymentCommand {

  private final PaymentAttemptFactory paymentAttemptFactory;
  private final PaymentService paymentService;
  private final CommandValidator commandValidator;

  public PaymentResult execute(ApplyPaymentCommandData data) {
    TenantContext tenantContext = TenantContextThreadLocal.requireTenantContext();
    if (!tenantContext.getRoles().contains("AP_ADMIN")
        && !tenantContext.getRoles().contains("AP_OPERATOR")) {
      throw new ForbiddenException("Only AP Admin or AP Operator may apply payments");
    }
    commandValidator.validate(data);
    PaymentAttempt attempt =
        paymentAttemptFactory.create(
            data.getProvider(),
            data.getProviderPaymentId(),
            data.getInvoiceId(),
            data.getSourceAccountId(),
            data.getAmountMinor(),
            data.getCurrency(),
            data.getOccurredAt());
    return paymentService.apply(attempt);
  }

  @Builder
  @Data
  public static class ApplyPaymentCommandData {
    @NotBlank
    @Size(max = 80)
    private String provider;

    @NotBlank
    @Size(max = 160)
    private String providerPaymentId;

    @NotNull private Long invoiceId;
    @NotNull private Long sourceAccountId;
    @Positive private long amountMinor;
    @NotNull private Currency currency;
    @NotNull private Instant occurredAt;
  }
}
