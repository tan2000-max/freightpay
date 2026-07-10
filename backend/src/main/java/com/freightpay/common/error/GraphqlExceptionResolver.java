package com.freightpay.common.error;

import com.freightpay.account.domain.exception.AccountConflictException;
import com.freightpay.account.domain.exception.AccountNotFoundException;
import com.freightpay.account.domain.exception.AccountNotPostableException;
import com.freightpay.common.idgen.IdGenerator;
import com.freightpay.fx.domain.exception.BackdatedExchangeRateException;
import com.freightpay.fx.domain.exception.ExchangeRateConflictException;
import com.freightpay.fx.domain.exception.RateNotFoundException;
import com.freightpay.identity.domain.exception.ForbiddenException;
import com.freightpay.invoice.domain.exception.InvoiceConflictException;
import com.freightpay.invoice.domain.exception.InvoiceImmutableException;
import com.freightpay.invoice.domain.exception.InvoiceNotFoundException;
import com.freightpay.ledger.domain.exception.IdempotencyConflictException;
import com.freightpay.ledger.domain.exception.JournalConflictException;
import com.freightpay.ledger.domain.exception.UnbalancedJournalException;
import com.freightpay.payment.domain.exception.PaymentIdempotencyConflictException;
import com.freightpay.payment.domain.exception.PaymentNotFoundException;
import com.freightpay.refund.domain.exception.RefundConflictException;
import com.freightpay.refund.domain.exception.RefundIdempotencyConflictException;
import com.freightpay.refund.domain.exception.RefundNotFoundException;
import com.freightpay.vendor.domain.exception.VendorConflictException;
import com.freightpay.vendor.domain.exception.VendorNotFoundException;
import graphql.GraphQLError;
import graphql.GraphqlErrorBuilder;
import graphql.schema.DataFetchingEnvironment;
import jakarta.validation.ConstraintViolationException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.graphql.execution.DataFetcherExceptionResolverAdapter;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class GraphqlExceptionResolver extends DataFetcherExceptionResolverAdapter {

  private final IdGenerator<Long> idGenerator;

  @Override
  protected GraphQLError resolveToSingleError(
      Throwable exception, DataFetchingEnvironment environment) {
    Long correlationId = idGenerator.newId();
    String code;
    ErrorType errorType;
    String message;
    if (exception instanceof AccountNotFoundException
        || exception instanceof VendorNotFoundException
        || exception instanceof InvoiceNotFoundException
        || exception instanceof PaymentNotFoundException
        || exception instanceof RefundNotFoundException
        || exception instanceof RateNotFoundException) {
      code = "NOT_FOUND";
      errorType = ErrorType.NOT_FOUND;
      message = "The requested resource was not found";
    } else if (exception instanceof ForbiddenException) {
      code = "FORBIDDEN";
      errorType = ErrorType.FORBIDDEN;
      message = exception.getMessage();
    } else if (exception instanceof PaymentIdempotencyConflictException
        || exception instanceof RefundIdempotencyConflictException
        || exception instanceof IdempotencyConflictException) {
      code = "IDEMPOTENCY_CONFLICT";
      errorType = ErrorType.BAD_REQUEST;
      message = exception.getMessage();
    } else if (exception instanceof AccountConflictException
        || exception instanceof VendorConflictException
        || exception instanceof InvoiceConflictException
        || exception instanceof InvoiceImmutableException
        || exception instanceof JournalConflictException
        || exception instanceof RefundConflictException
        || exception instanceof ExchangeRateConflictException
        || exception instanceof BackdatedExchangeRateException
        || exception instanceof AccountNotPostableException) {
      code = "CONFLICT";
      errorType = ErrorType.BAD_REQUEST;
      message = exception.getMessage();
    } else if (exception instanceof UnbalancedJournalException) {
      code = "LEDGER_IMBALANCE";
      errorType = ErrorType.BAD_REQUEST;
      message = exception.getMessage();
    } else if (exception instanceof ConstraintViolationException
        || exception instanceof IllegalArgumentException) {
      code = "VALIDATION_FAILED";
      errorType = ErrorType.BAD_REQUEST;
      message = "The request failed validation";
    } else {
      code = "INTERNAL_ERROR";
      errorType = ErrorType.INTERNAL_ERROR;
      message = "An internal error occurred";
      logger.error("GraphQL request failed; correlationId=" + correlationId, exception);
    }

    Map<String, Object> extensions = new LinkedHashMap<>();
    extensions.put("code", code);
    extensions.put("correlationId", correlationId.toString());
    if (exception instanceof ConstraintViolationException validationException) {
      List<Map<String, String>> fieldErrors =
          validationException.getConstraintViolations().stream()
              .map(
                  violation ->
                      Map.of(
                          "field", violation.getPropertyPath().toString(),
                          "message", violation.getMessage()))
              .toList();
      extensions.put("fieldErrors", fieldErrors);
    }
    return GraphqlErrorBuilder.newError(environment)
        .errorType(errorType)
        .message(message)
        .extensions(extensions)
        .build();
  }
}
