package com.freightpay.identity.infra.http;

import com.freightpay.identity.domain.exception.AuthenticationFailedException;
import com.freightpay.identity.domain.exception.ForbiddenException;
import com.freightpay.identity.domain.exception.RateLimitExceededException;
import com.freightpay.identity.domain.exception.RefreshTokenReuseException;
import com.freightpay.identity.domain.exception.RevokedSessionException;
import lombok.AllArgsConstructor;
import lombok.Data;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class IdentityExceptionHandler {

  @ExceptionHandler(AuthenticationFailedException.class)
  ResponseEntity<ErrorResponse> authenticationFailed(AuthenticationFailedException exception) {
    return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
        .body(new ErrorResponse("AUTHENTICATION_FAILED", exception.getMessage()));
  }

  @ExceptionHandler({ForbiddenException.class})
  ResponseEntity<ErrorResponse> forbidden(RuntimeException exception) {
    return ResponseEntity.status(HttpStatus.FORBIDDEN)
        .body(new ErrorResponse("FORBIDDEN", exception.getMessage()));
  }

  @ExceptionHandler({RefreshTokenReuseException.class, RevokedSessionException.class})
  ResponseEntity<ErrorResponse> invalidSession(RuntimeException exception) {
    return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
        .body(new ErrorResponse("INVALID_SESSION", exception.getMessage()));
  }

  @ExceptionHandler(RateLimitExceededException.class)
  ResponseEntity<ErrorResponse> rateLimited(RateLimitExceededException exception) {
    return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
        .body(new ErrorResponse("RATE_LIMITED", exception.getMessage()));
  }

  @Data
  @AllArgsConstructor
  static class ErrorResponse {
    private String code;
    private String message;
  }
}
