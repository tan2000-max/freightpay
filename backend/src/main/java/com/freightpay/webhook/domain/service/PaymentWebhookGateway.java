package com.freightpay.webhook.domain.service;

import com.freightpay.common.command.CommandExecutor;
import com.freightpay.common.multitenant.TenantContext;
import com.freightpay.payment.domain.dto.PaymentAttempt;
import com.freightpay.payment.domain.service.PaymentAttemptFactory;
import com.freightpay.webhook.domain.dto.WebhookConfigurationCandidate;
import com.freightpay.webhook.domain.dto.WebhookDelivery;
import com.freightpay.webhook.domain.dto.WebhookPaymentResult;
import com.freightpay.webhook.domain.exception.WebhookAuthenticationException;
import com.freightpay.webhook.domain.exception.WebhookPayloadException;
import com.freightpay.webhook.infra.http.PaymentWebhookRequest;
import com.freightpay.webhook.infra.security.HmacVerifier;
import com.freightpay.webhook.infra.security.WebhookSecretCipher;
import java.time.Clock;
import java.time.Instant;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
@RequiredArgsConstructor
public class PaymentWebhookGateway {

  private static final int MAX_BODY_BYTES = 64 * 1024;
  private static final long REPLAY_WINDOW_SECONDS = 300;
  private static final Set<String> PAYMENT_FIELDS =
      Set.of(
          "type",
          "provider",
          "providerPaymentId",
          "invoiceId",
          "sourceAccountId",
          "amountMinor",
          "currency",
          "occurredAt");

  private final CommandExecutor commandExecutor;
  private final WebhookConfigurationLookupService webhookConfigurationLookupService;
  private final WebhookSecretCipher webhookSecretCipher;
  private final HmacVerifier hmacVerifier;
  private final PaymentAttemptFactory paymentAttemptFactory;
  private final PaymentWebhookService paymentWebhookService;
  private final ObjectMapper objectMapper;
  private final Clock clock;

  public WebhookPaymentResult process(
      String tenantPublicKey,
      String eventId,
      String timestampHeader,
      String signature,
      byte[] exactBody) {
    if (tenantPublicKey == null
        || tenantPublicKey.isBlank()
        || tenantPublicKey.length() > 100
        || eventId == null
        || eventId.isBlank()
        || eventId.length() > 160
        || exactBody == null
        || exactBody.length == 0
        || exactBody.length > MAX_BODY_BYTES) {
      throw new WebhookAuthenticationException();
    }
    long timestamp;
    try {
      timestamp = Long.parseLong(timestampHeader);
    } catch (RuntimeException exception) {
      throw new WebhookAuthenticationException();
    }
    long nowEpochSecond = Instant.now(clock).getEpochSecond();
    if (timestamp < nowEpochSecond - REPLAY_WINDOW_SECONDS
        || timestamp > nowEpochSecond + REPLAY_WINDOW_SECONDS) {
      throw new WebhookAuthenticationException();
    }

    WebhookConfigurationCandidate candidate =
        commandExecutor.executeAsRoot(
            () -> webhookConfigurationLookupService.find(tenantPublicKey));
    String currentSecret =
        webhookSecretCipher.decrypt(
            candidate.getCurrentSecretCiphertext(),
            candidate.getTenantId(),
            candidate.getPublicKey());
    boolean verified = hmacVerifier.verify(currentSecret, timestamp, eventId, exactBody, signature);
    Instant now = Instant.now(clock);
    if (!verified
        && candidate.getPreviousSecretCiphertext() != null
        && !now.isAfter(candidate.getPreviousValidUntil())) {
      String previousSecret =
          webhookSecretCipher.decrypt(
              candidate.getPreviousSecretCiphertext(),
              candidate.getTenantId(),
              candidate.getPublicKey());
      verified = hmacVerifier.verify(previousSecret, timestamp, eventId, exactBody, signature);
    }
    if (!verified) {
      throw new WebhookAuthenticationException();
    }

    PaymentWebhookRequest request = parse(exactBody);
    if (!"invoice.payment_succeeded".equals(request.getType())) {
      throw new WebhookPayloadException("Unsupported webhook event type");
    }
    PaymentAttempt attempt;
    try {
      attempt =
          paymentAttemptFactory.create(
              request.getProvider(),
              request.getProviderPaymentId(),
              request.getInvoiceId(),
              request.getSourceAccountId(),
              request.getAmountMinor(),
              request.getCurrency(),
              request.getOccurredAt());
    } catch (IllegalArgumentException exception) {
      throw new WebhookPayloadException(exception.getMessage(), exception);
    }
    WebhookDelivery delivery = WebhookDelivery.builder().eventId(eventId).receivedAt(now).build();
    TenantContext systemContext =
        TenantContext.builder().tenantId(candidate.getTenantId()).roles(Set.of("WEBHOOK")).build();
    return commandExecutor.executeWithinTenant(
        systemContext, () -> paymentWebhookService.process(delivery, attempt));
  }

  private PaymentWebhookRequest parse(byte[] exactBody) {
    try {
      JsonNode root =
          objectMapper
              .reader()
              .with(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
              .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
              .readTree(exactBody);
      if (root == null
          || !root.isObject()
          || !Set.copyOf(root.propertyNames()).equals(PAYMENT_FIELDS)) {
        throw new WebhookPayloadException("Webhook JSON fields do not match the payment contract");
      }
      return objectMapper.treeToValue(root, PaymentWebhookRequest.class);
    } catch (JacksonException exception) {
      throw new WebhookPayloadException("Webhook body is not valid strict JSON", exception);
    }
  }
}
