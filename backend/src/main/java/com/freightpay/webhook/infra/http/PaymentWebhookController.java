package com.freightpay.webhook.infra.http;

import com.freightpay.payment.domain.entity.Payment;
import com.freightpay.webhook.domain.dto.WebhookPaymentResult;
import com.freightpay.webhook.domain.service.PaymentWebhookGateway;
import jakarta.servlet.http.HttpServletRequest;
import lombok.Builder;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/webhooks")
@RequiredArgsConstructor
public class PaymentWebhookController {

  private final PaymentWebhookGateway paymentWebhookGateway;
  private final WebhookRateLimiter webhookRateLimiter;

  @PostMapping(value = "/payments", consumes = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<PaymentWebhookResponse> payment(
      @RequestHeader("X-FreightPay-Tenant-Key") String tenantPublicKey,
      @RequestHeader("X-FreightPay-Event-Id") String eventId,
      @RequestHeader("X-FreightPay-Timestamp") String timestamp,
      @RequestHeader("X-FreightPay-Signature") String signature,
      @RequestBody byte[] exactBody,
      HttpServletRequest servletRequest) {
    webhookRateLimiter.check(tenantPublicKey, servletRequest.getRemoteAddr());
    WebhookPaymentResult result =
        paymentWebhookGateway.process(tenantPublicKey, eventId, timestamp, signature, exactBody);
    Payment payment = result.getPaymentResult().getPayment();
    return ResponseEntity.status(result.getHttpStatus())
        .body(
            PaymentWebhookResponse.builder()
                .status(payment.getOutcome().name())
                .code(payment.getRejectionCode() == null ? null : payment.getRejectionCode().name())
                .replayed(result.getPaymentResult().isReplayed())
                .paymentId(payment.getId())
                .invoiceId(payment.getInvoiceId())
                .sourceAmountMinor(payment.getSourceAmountMinor())
                .sourceCurrency(payment.getSourceCurrency().name())
                .appliedInvoiceAmountMinor(payment.getAppliedInvoiceAmountMinor())
                .invoiceCurrency(payment.getInvoiceCurrency().name())
                .invoiceOutstandingMinor(payment.getInvoiceOutstandingMinor())
                .correlationId(payment.getCorrelationId())
                .build());
  }

  @Builder
  @Data
  public static class PaymentWebhookResponse {
    private String status;
    private String code;
    private boolean replayed;
    private Long paymentId;
    private Long invoiceId;
    private long sourceAmountMinor;
    private String sourceCurrency;
    private Long appliedInvoiceAmountMinor;
    private String invoiceCurrency;
    private long invoiceOutstandingMinor;
    private Long correlationId;
  }
}
