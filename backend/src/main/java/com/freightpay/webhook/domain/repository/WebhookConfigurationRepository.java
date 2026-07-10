package com.freightpay.webhook.domain.repository;

import com.freightpay.common.repository.FreightPayRepository;
import com.freightpay.webhook.domain.entity.WebhookConfiguration;
import java.util.Optional;

public interface WebhookConfigurationRepository
    extends FreightPayRepository<WebhookConfiguration, Long> {

  Optional<WebhookConfiguration> findByPublicKey(String publicKey);

  Optional<WebhookConfiguration> findByPublicKeyAndActiveTrue(String publicKey);
}
