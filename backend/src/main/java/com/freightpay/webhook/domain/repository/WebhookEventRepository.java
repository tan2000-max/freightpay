package com.freightpay.webhook.domain.repository;

import com.freightpay.common.repository.FreightPayRepository;
import com.freightpay.webhook.domain.entity.WebhookEvent;
import java.util.Optional;

public interface WebhookEventRepository extends FreightPayRepository<WebhookEvent, Long> {

  Optional<WebhookEvent> findByProviderAndEventId(String provider, String eventId);
}
