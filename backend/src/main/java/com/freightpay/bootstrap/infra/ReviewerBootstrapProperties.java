package com.freightpay.bootstrap.infra;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

@Component
@ConfigurationProperties("freightpay.bootstrap")
@ConditionalOnProperty(name = "freightpay.bootstrap.enabled", havingValue = "true")
@Validated
@Data
public class ReviewerBootstrapProperties {

  @NotBlank private String password;
}
