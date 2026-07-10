package com.freightpay.common.error;

import static org.assertj.core.api.Assertions.assertThat;

import com.freightpay.common.command.CommandExecutor;
import com.freightpay.common.multitenant.TenantContext;
import com.freightpay.support.PostgresIntegrationTest;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.graphql.ExecutionGraphQlService;
import org.springframework.graphql.test.tester.ExecutionGraphQlServiceTester;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.jdbc.core.simple.JdbcClient;

class GraphqlErrorContractIntegrationTest extends PostgresIntegrationTest {

  @Autowired private CommandExecutor commandExecutor;
  @Autowired private ExecutionGraphQlService executionGraphQlService;
  @Autowired private JdbcClient jdbcClient;

  private GraphQlTester graphQlTester;
  private TenantContext auditor;

  @BeforeEach
  void setUp() {
    jdbcClient
        .sql(
            """
            insert into identity_schema.tenant
              (id, public_key, name, base_currency, time_zone, active, created_at, updated_at)
            values (1001, 'northstar', 'Northstar', 'USD', 'America/Chicago', true, now(), now())
            """)
        .update();
    graphQlTester = ExecutionGraphQlServiceTester.create(executionGraphQlService);
    auditor =
        TenantContext.builder()
            .tenantId(1001L)
            .userId(2002L)
            .membershipId(3003L)
            .roles(Set.of("AUDITOR"))
            .build();
  }

  @Test
  void missingTenantResourceReturnsStableCodeAndCorrelationId() {
    GraphQlTester.Response response =
        commandExecutor.executeWithinTenant(
            auditor,
            () -> graphQlTester.document("query { account(id: \"999999\") { id } }").execute());

    response
        .errors()
        .satisfy(
            errors -> {
              assertThat(errors).hasSize(1);
              assertThat(errors.getFirst().getExtensions()).containsEntry("code", "NOT_FOUND");
              assertThat(errors.getFirst().getExtensions().get("correlationId"))
                  .asString()
                  .isNotBlank();
              assertThat(errors.getFirst().getMessage()).doesNotContain("account_schema");
            });
  }
}
