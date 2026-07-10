package com.freightpay.account.infra.graphql;

import static org.assertj.core.api.Assertions.assertThat;

import com.freightpay.common.command.CommandExecutor;
import com.freightpay.common.multitenant.TenantContext;
import com.freightpay.support.PostgresIntegrationTest;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.graphql.ExecutionGraphQlService;
import org.springframework.graphql.test.tester.ExecutionGraphQlServiceTester;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.jdbc.core.simple.JdbcClient;

class AccountGraphqlIntegrationTest extends PostgresIntegrationTest {

  private static final UUID TENANT_ID = UUID.fromString("10000000-0000-0000-0000-000000000001");

  @Autowired private CommandExecutor commandExecutor;
  @Autowired private ExecutionGraphQlService executionGraphQlService;
  @Autowired private JdbcClient jdbcClient;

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
            .userId(UUID.randomUUID())
            .membershipId(UUID.randomUUID())
            .roles(Set.of("AP_ADMIN"))
            .build();
  }

  @Test
  void accountMutationReturnsTypedObjectAndCorrelationId() {
    GraphQlTester.Response response = createAccount("CASH-USD");

    response.path("createAccount.account.code").entity(String.class).isEqualTo("CASH-USD");
    response.path("createAccount.correlationId").entity(String.class).satisfies(UUID::fromString);
  }

  @Test
  void accountAndVendorCollectionsUseOpaqueCursorPagination() {
    createAccount("1000-CASH");
    createAccount("2000-AP");
    createAccount("3000-FUEL");

    GraphQlTester.Response firstPage =
        execute(
            """
            query {
              accounts(first: 2) {
                edges { cursor node { code } }
                pageInfo { hasNextPage endCursor }
              }
            }
            """);
    firstPage.path("accounts.edges").entityList(Object.class).hasSize(2);
    firstPage.path("accounts.pageInfo.hasNextPage").entity(Boolean.class).isEqualTo(true);
    String cursor = firstPage.path("accounts.pageInfo.endCursor").entity(String.class).get();
    assertThat(cursor).doesNotMatch("[0-9a-f]{8}-[0-9a-f-]{27}");

    execute(
            """
            query($after: String!) {
              accounts(first: 2, after: $after) {
                edges { node { code } }
                pageInfo { hasNextPage }
              }
            }
            """,
            "after",
            cursor)
        .path("accounts.edges")
        .entityList(Object.class)
        .hasSize(1);

    execute(
            """
            mutation {
              createVendor(input: {
                name: "Atlas Freight",
                externalReference: "ATLAS-1",
                remittanceEmail: "ap@atlas.test",
                defaultCurrency: USD,
                defaultPaymentTermsDays: 30
              }) {
                vendor { name externalReference }
                correlationId
              }
            }
            """)
        .path("createVendor.vendor.name")
        .entity(String.class)
        .isEqualTo("Atlas Freight");
  }

  private GraphQlTester.Response createAccount(String code) {
    return execute(
        """
        mutation($code: String!) {
          createAccount(input: {
            code: $code,
            name: $code,
            accountType: ASSET,
            purpose: GENERAL,
            currency: USD
          }) {
            account { id code name accountType purpose currency active }
            correlationId
          }
        }
        """,
        "code",
        code);
  }

  private GraphQlTester.Response execute(String document) {
    return commandExecutor.executeWithinTenant(
        admin, () -> graphQlTester.document(document).execute());
  }

  private GraphQlTester.Response execute(String document, String variable, Object value) {
    return commandExecutor.executeWithinTenant(
        admin, () -> graphQlTester.document(document).variable(variable, value).execute());
  }
}
