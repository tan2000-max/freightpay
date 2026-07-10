package com.freightpay.webhook.domain.command;

import com.freightpay.audit.domain.command.RecordAuditEventCommand;
import com.freightpay.audit.domain.command.RecordAuditEventCommand.RecordAuditEventCommandData;
import com.freightpay.audit.domain.entity.AuditEvent;
import com.freightpay.common.idgen.IdGenerator;
import com.freightpay.common.multitenant.TenantContext;
import com.freightpay.common.multitenant.TenantContextThreadLocal;
import com.freightpay.common.text.TextNormalizer;
import com.freightpay.identity.domain.exception.ForbiddenException;
import com.freightpay.webhook.domain.dto.WebhookSecretRotationResult;
import com.freightpay.webhook.domain.entity.WebhookConfiguration;
import com.freightpay.webhook.domain.repository.WebhookConfigurationRepository;
import com.freightpay.webhook.infra.security.WebhookSecretCipher;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class RotateWebhookSecretCommand {

  private static final Duration PREVIOUS_SECRET_OVERLAP = Duration.ofMinutes(15);

  private final WebhookConfigurationRepository webhookConfigurationRepository;
  private final WebhookSecretCipher webhookSecretCipher;
  private final IdGenerator<Long> idGenerator;
  private final RecordAuditEventCommand recordAuditEventCommand;
  private final Clock clock;
  private final SecureRandom secureRandom = new SecureRandom();

  @Transactional
  public WebhookSecretRotationResult execute(String requestedPublicKey) {
    TenantContext tenantContext = TenantContextThreadLocal.requireTenantContext();
    if (!tenantContext.getRoles().contains("AP_ADMIN")) {
      throw new ForbiddenException("Only AP Admin may rotate webhook secrets");
    }
    String publicKey = TextNormalizer.display(requestedPublicKey);
    if (publicKey == null
        || publicKey.length() < 8
        || publicKey.length() > 100
        || !publicKey.matches("[A-Za-z0-9_-]+")) {
      throw new IllegalArgumentException(
          "Webhook public key must be 8-100 letters, numbers, underscores, or hyphens");
    }

    byte[] secretBytes = new byte[32];
    secureRandom.nextBytes(secretBytes);
    String secret = Base64.getUrlEncoder().withoutPadding().encodeToString(secretBytes);
    Instant now = Instant.now(clock);
    WebhookConfiguration configuration =
        webhookConfigurationRepository.findByPublicKey(publicKey).orElse(null);
    Instant previousValidUntil = null;
    if (configuration == null) {
      configuration = new WebhookConfiguration();
      configuration.setId(idGenerator.newId());
      configuration.setPublicKey(publicKey);
      configuration.setCreatedAt(now);
    } else {
      configuration.setPreviousSecretCiphertext(configuration.getCurrentSecretCiphertext());
      previousValidUntil = now.plus(PREVIOUS_SECRET_OVERLAP);
      configuration.setPreviousValidUntil(previousValidUntil);
    }
    configuration.setCurrentSecretCiphertext(
        webhookSecretCipher.encrypt(secret, tenantContext.getTenantId(), publicKey));
    configuration.setActive(true);
    configuration.setUpdatedAt(now);
    WebhookConfiguration saved = webhookConfigurationRepository.saveAndFlush(configuration);

    AuditEvent auditEvent =
        recordAuditEventCommand.execute(
            RecordAuditEventCommandData.builder()
                .action("WEBHOOK_SECRET_ROTATED")
                .targetType("WebhookConfiguration")
                .targetId(saved.getId())
                .metadata(
                    Map.of(
                        "publicKey",
                        saved.getPublicKey(),
                        "hasPreviousSecret",
                        saved.getPreviousSecretCiphertext() != null))
                .build());
    return new WebhookSecretRotationResult(
        saved.getPublicKey(), secret, previousValidUntil, auditEvent.getCorrelationId());
  }
}
