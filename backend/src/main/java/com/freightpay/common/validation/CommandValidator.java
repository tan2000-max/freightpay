package com.freightpay.common.validation;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class CommandValidator {

  private final Validator validator;

  public void validate(Object commandData) {
    if (commandData == null) {
      throw new IllegalArgumentException("Command data is required");
    }
    Set<ConstraintViolation<Object>> violations = validator.validate(commandData);
    if (!violations.isEmpty()) {
      throw new ConstraintViolationException(violations);
    }
  }
}
