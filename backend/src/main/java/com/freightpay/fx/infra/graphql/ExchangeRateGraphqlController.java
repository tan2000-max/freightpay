package com.freightpay.fx.infra.graphql;

import com.freightpay.common.pagination.CursorConnection;
import com.freightpay.fx.domain.command.CreateExchangeRateCommand;
import com.freightpay.fx.domain.command.CreateExchangeRateCommand.CreateExchangeRateCommandData;
import com.freightpay.fx.domain.entity.ExchangeRate;
import com.freightpay.fx.domain.query.ExchangeRateQueryService;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

@Controller
@RequiredArgsConstructor
public class ExchangeRateGraphqlController {

  private final ExchangeRateQueryService exchangeRateQueryService;
  private final CreateExchangeRateCommand createExchangeRateCommand;

  @QueryMapping
  public CursorConnection<ExchangeRate> exchangeRates(
      @Argument Integer first, @Argument String after) {
    return exchangeRateQueryService.list(first, after);
  }

  @MutationMapping
  public ExchangeRatePayload createExchangeRate(
      @Argument("input") CreateExchangeRateCommandData data) {
    ExchangeRate rate = createExchangeRateCommand.execute(data);
    return new ExchangeRatePayload(rate, rate.getCorrelationId());
  }

  @Value
  public static class ExchangeRatePayload {
    ExchangeRate exchangeRate;
    Long correlationId;
  }
}
