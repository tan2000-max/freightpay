package com.freightpay.webhook.infra.http;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.freightpay.common.multitenant.TenantContext;
import com.freightpay.payment.PaymentIntegrationTestSupport;
import com.freightpay.payment.domain.repository.PaymentApplicationRepository;
import com.freightpay.webhook.domain.command.RotateWebhookSecretCommand;
import com.freightpay.webhook.domain.repository.WebhookConfigurationRepository;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Set;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.ObjectMapper;

@TestPropertySource(
    properties =
        "freightpay.security.webhook.master-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=")
class PaymentWebhookControllerIntegrationTest extends PaymentIntegrationTestSupport {

  private static final String WEBHOOK_KEY = "whk_northstar";
  private static final String EVENT_ID = "evt_demo_1001";

  @Autowired private Clock clock;
  @Autowired private PaymentApplicationRepository paymentApplicationRepository;
  @Autowired private RotateWebhookSecretCommand rotateWebhookSecretCommand;
  @Autowired private WebhookConfigurationRepository webhookConfigurationRepository;
  @Autowired private PaymentWebhookController paymentWebhookController;
  @Autowired private ObjectMapper objectMapper;

  private MockMvc mockMvc;
  private String secret;

  @BeforeEach
  void configureWebhook() {
    mockMvc =
        MockMvcBuilders.standaloneSetup(paymentWebhookController)
            .setControllerAdvice(new WebhookExceptionHandler())
            .build();
    secret =
        commandExecutor
            .executeWithinTenant(admin(), () -> rotateWebhookSecretCommand.execute(WEBHOOK_KEY))
            .getSecret();
  }

  @Test
  void identicalSignedDeliveryCreatesOneFinancialEffectAndThenReplays() throws Exception {
    String body = body("pay-webhook-1", 4_000);
    long timestamp = Instant.now(clock).getEpochSecond();

    long firstPaymentId =
        objectMapper
            .readTree(
                mockMvc
                    .perform(
                        signedRequest(
                            EVENT_ID, timestamp, body, signature(EVENT_ID, timestamp, body)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("APPLIED"))
                    .andExpect(jsonPath("$.replayed").value(false))
                    .andExpect(jsonPath("$.appliedInvoiceAmountMinor").value(5_400))
                    .andReturn()
                    .getResponse()
                    .getContentAsByteArray())
            .get("paymentId")
            .asLong();

    mockMvc
        .perform(signedRequest(EVENT_ID, timestamp, body, signature(EVENT_ID, timestamp, body)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("APPLIED"))
        .andExpect(jsonPath("$.replayed").value(true))
        .andExpect(jsonPath("$.paymentId").value(firstPaymentId));
    mockMvc
        .perform(
            signedRequest(
                "evt_demo_1002", timestamp, body, signature("evt_demo_1002", timestamp, body)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.replayed").value(true))
        .andExpect(jsonPath("$.paymentId").value(firstPaymentId));

    assertThat(
            commandExecutor.executeWithinTenant(
                operator(),
                () ->
                    paymentApplicationRepository.findByInvoiceIdOrderByCreatedAtAsc(
                        sentInvoice.getId())))
        .hasSize(1);
  }

  @Test
  void signatureTimestampAndChangedEventPayloadAreRejected() throws Exception {
    String body = body("pay-webhook-auth", 2_000);
    long timestamp = Instant.now(clock).getEpochSecond();

    mockMvc
        .perform(signedRequest("evt_bad_signature", timestamp, body, "v1=" + "0".repeat(64)))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("WEBHOOK_AUTHENTICATION_FAILED"));
    mockMvc
        .perform(
            signedRequest(
                "evt_stale", timestamp - 301, body, signature("evt_stale", timestamp - 301, body)))
        .andExpect(status().isUnauthorized());

    mockMvc
        .perform(signedRequest(EVENT_ID, timestamp, body, signature(EVENT_ID, timestamp, body)))
        .andExpect(status().isOk());
    String changed = body("pay-webhook-auth", 2_001);
    mockMvc
        .perform(
            signedRequest(EVENT_ID, timestamp, changed, signature(EVENT_ID, timestamp, changed)))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("IDEMPOTENCY_CONFLICT"));

    String duplicateField = body.replace("\"provider\":", "\"provider\":\"SHADOW\",\"provider\":");
    mockMvc
        .perform(
            signedRequest(
                "evt_duplicate",
                timestamp,
                duplicateField,
                signature("evt_duplicate", timestamp, duplicateField)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("INVALID_WEBHOOK_PAYLOAD"));
  }

  @Test
  void rotatedSecretIsEncryptedAndPreviousSecretWorksDuringOverlap() throws Exception {
    String previousSecret = secret;
    secret =
        commandExecutor
            .executeWithinTenant(admin(), () -> rotateWebhookSecretCommand.execute(WEBHOOK_KEY))
            .getSecret();
    String body = body("pay-overlap", 1_000);
    long timestamp = Instant.now(clock).getEpochSecond();

    mockMvc
        .perform(
            signedRequest(
                "evt_overlap",
                timestamp,
                body,
                signature(previousSecret, "evt_overlap", timestamp, body)))
        .andExpect(status().isOk());
    commandExecutor.executeWithinTenant(
        admin(),
        () -> {
          var configuration =
              webhookConfigurationRepository.findByPublicKey(WEBHOOK_KEY).orElseThrow();
          assertThat(configuration.getCurrentSecretCiphertext()).doesNotContain(secret);
          assertThat(configuration.getPreviousSecretCiphertext()).doesNotContain(previousSecret);
          return null;
        });
  }

  private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder signedRequest(
      String eventId, long timestamp, String body, String signature) {
    return post("/webhooks/payments")
        .contentType(MediaType.APPLICATION_JSON)
        .header("X-FreightPay-Tenant-Key", WEBHOOK_KEY)
        .header("X-FreightPay-Event-Id", eventId)
        .header("X-FreightPay-Timestamp", timestamp)
        .header("X-FreightPay-Signature", signature)
        .content(body);
  }

  private String body(String providerPaymentId, long amountMinor) {
    return """
        {"type":"invoice.payment_succeeded","provider":"FREIGHTPAY_DEMO",\
        "providerPaymentId":"%s","invoiceId":%d,"sourceAccountId":%d,\
        "amountMinor":%d,"currency":"USD","occurredAt":"2026-07-10T10:30:00Z"}
        """
        .formatted(providerPaymentId, sentInvoice.getId(), CASH_USD, amountMinor)
        .strip();
  }

  private String signature(String eventId, long timestamp, String body) throws Exception {
    return signature(secret, eventId, timestamp, body);
  }

  private String signature(String signingSecret, String eventId, long timestamp, String body)
      throws Exception {
    Mac mac = Mac.getInstance("HmacSHA256");
    mac.init(new SecretKeySpec(signingSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
    mac.update(("v1:" + timestamp + ":" + eventId + ":").getBytes(StandardCharsets.UTF_8));
    return "v1=" + HexFormat.of().formatHex(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
  }

  private TenantContext admin() {
    return TenantContext.builder()
        .tenantId(TENANT_ID)
        .userId(7007L)
        .membershipId(8008L)
        .roles(Set.of("AP_ADMIN"))
        .build();
  }
}
