package com.freightpay.fx.infra.graphql;

import static org.assertj.core.api.Assertions.assertThat;

import com.freightpay.common.command.CommandExecutor;
import com.freightpay.common.multitenant.TenantContext;
import com.freightpay.support.PostgresIntegrationTest;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.graphql.ExecutionGraphQlService;
import org.springframework.graphql.test.tester.ExecutionGraphQlServiceTester;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.jdbc.core.simple.JdbcClient;

class ExchangeRateGraphqlIntegrationTest extends PostgresIntegrationTest {

  private static final Long TENANT_ID = 1001L;

  @Autowired private CommandExecutor commandExecutor;
  @Autowired private ExecutionGraphQlService executionGraphQlService;
  @Autowired private JdbcClient jdbcClient;
  @Autowired private Clock clock;

  private GraphQlTester graphQlTester;
  private TenantContext admin;

  @BeforeEach
  void setUp() {
    jdbcClient
        .sql(
            """
            insert into identity_schema.tenant
              (id, public_key, name, base_currency, time_zone, active, created_at, updated_at)
            values (:id, 'northstar', 'Northstar', 'USD', 'America/Chicago', true, now(), now())
            """)
        .param("id", TENANT_ID)
        .update();
    graphQlTester = ExecutionGraphQlServiceTester.create(executionGraphQlService);
    admin =
        TenantContext.builder()
            .tenantId(TENANT_ID)
            .userId(3003L)
            .membershipId(4004L)
            .roles(Set.of("AP_ADMIN"))
            .build();
  }

  @Test
  void createsAndListsImmutableRateVersions() {
    LocalDate effectiveDate =
        LocalDate.now(clock.withZone(ZoneId.of("America/Chicago"))).plusDays(1);

    execute(
            """
            mutation($rate: BigDecimal!, $effectiveDate: Date!) {
              createExchangeRate(input: { rate: $rate, effectiveDate: $effectiveDate }) {
                exchangeRate { id baseCurrency quoteCurrency rate effectiveDate createdAt }
                correlationId
              }
            }
            """,
            "rate",
            "1.370000000000",
            "effectiveDate",
            effectiveDate.toString())
        .path("createExchangeRate.exchangeRate.rate")
        .entity(String.class)
        .isEqualTo("1.370000000000");

    GraphQlTester.Response response =
        execute(
            """
            query {
              exchangeRates(first: 25) {
                edges { cursor node { baseCurrency quoteCurrency rate effectiveDate } }
                pageInfo { hasNextPage endCursor }
              }
            }
            """);

    response.path("exchangeRates.edges").entityList(Object.class).hasSize(1);
    response.path("exchangeRates.edges[0].node.baseCurrency").entity(String.class).isEqualTo("USD");
    response
        .path("exchangeRates.edges[0].node.quoteCurrency")
        .entity(String.class)
        .isEqualTo("CAD");
    String cursor = response.path("exchangeRates.edges[0].cursor").entity(String.class).get();
    assertThat(cursor).doesNotContain(effectiveDate.toString());
  }

  private GraphQlTester.Response execute(String document, Object... variables) {
    return commandExecutor.executeWithinTenant(
        admin,
        () -> {
          GraphQlTester.Request<?> request = graphQlTester.document(document);
          for (int index = 0; index < variables.length; index += 2) {
            request = request.variable((String) variables[index], variables[index + 1]);
          }
          return request.execute();
        });
  }
}
