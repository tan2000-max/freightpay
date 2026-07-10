package com.freightpay.bootstrap.infra;

import com.freightpay.bootstrap.domain.command.SeedReviewerEnvironmentCommand;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile({"local", "render"})
@ConditionalOnProperty(name = "freightpay.bootstrap.enabled", havingValue = "true")
@RequiredArgsConstructor
public class ReviewerDataInitializer implements ApplicationRunner {

  private final ReviewerBootstrapProperties properties;
  private final SeedReviewerEnvironmentCommand seedReviewerEnvironmentCommand;

  @Override
  public void run(ApplicationArguments arguments) {
    seedReviewerEnvironmentCommand.execute(properties.getPassword());
  }
}
