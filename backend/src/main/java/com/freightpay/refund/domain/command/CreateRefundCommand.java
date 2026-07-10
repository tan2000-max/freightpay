package com.freightpay.refund.domain.command;

import com.freightpay.common.multitenant.TenantContextThreadLocal;
import com.freightpay.common.validation.CommandValidator;
import com.freightpay.identity.domain.exception.ForbiddenException;
import com.freightpay.refund.domain.dto.RefundAttempt;
import com.freightpay.refund.domain.dto.RefundResult;
import com.freightpay.refund.domain.service.RefundAttemptFactory;
import com.freightpay.refund.domain.service.RefundService;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Builder;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class CreateRefundCommand {

  private final RefundAttemptFactory refundAttemptFactory;
  private final RefundService refundService;
  private final CommandValidator commandValidator;

  public RefundResult execute(CreateRefundCommandData data) {
    if (!TenantContextThreadLocal.requireTenantContext().getRoles().contains("AP_ADMIN")) {
      throw new ForbiddenException("Only AP Admin may create refunds");
    }
    commandValidator.validate(data);
    RefundAttempt attempt =
        refundAttemptFactory.create(
            data.getPaymentId(),
            data.getProvider(),
            data.getProviderRefundId(),
            data.getAmountMinor(),
            data.getReason());
    return refundService.create(attempt);
  }

  @Builder
  @Data
  public static class CreateRefundCommandData {
    @NotNull private Long paymentId;

    @NotBlank
    @Size(max = 80)
    private String provider;

    @NotBlank
    @Size(max = 160)
    private String providerRefundId;

    @Positive private long amountMinor;

    @NotBlank
    @Size(max = 500)
    private String reason;
  }
}
