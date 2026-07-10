package com.freightpay.webhook.domain.service;

import com.freightpay.webhook.domain.dto.WebhookConfigurationCandidate;
import com.freightpay.webhook.domain.exception.WebhookAuthenticationException;
import com.freightpay.webhook.domain.repository.WebhookConfigurationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class WebhookConfigurationLookupService {

  private final WebhookConfigurationRepository webhookConfigurationRepository;

  @Transactional(readOnly = true)
  public WebhookConfigurationCandidate find(String publicKey) {
    return webhookConfigurationRepository
        .findByPublicKeyAndActiveTrue(publicKey)
        .map(
            configuration ->
                WebhookConfigurationCandidate.builder()
                    .tenantId(configuration.getTenantId())
                    .publicKey(configuration.getPublicKey())
                    .currentSecretCiphertext(configuration.getCurrentSecretCiphertext())
                    .previousSecretCiphertext(configuration.getPreviousSecretCiphertext())
                    .previousValidUntil(configuration.getPreviousValidUntil())
                    .build())
        .orElseThrow(WebhookAuthenticationException::new);
  }
}
