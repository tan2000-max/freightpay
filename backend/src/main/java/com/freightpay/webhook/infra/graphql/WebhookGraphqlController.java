package com.freightpay.webhook.infra.graphql;

import com.freightpay.webhook.domain.command.RotateWebhookSecretCommand;
import com.freightpay.webhook.domain.dto.WebhookSecretRotationResult;
import lombok.RequiredArgsConstructor;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.stereotype.Controller;

@Controller
@RequiredArgsConstructor
public class WebhookGraphqlController {

  private final RotateWebhookSecretCommand rotateWebhookSecretCommand;

  @MutationMapping
  public WebhookSecretRotationResult rotateWebhookSecret(@Argument String publicKey) {
    return rotateWebhookSecretCommand.execute(publicKey);
  }
}
