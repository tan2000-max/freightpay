package com.freightpay.ledger.infra.graphql;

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

class LedgerGraphqlIntegrationTest extends PostgresIntegrationTest {

  private static final Long TENANT_ID = 1001L;
  private static final Long DEBIT_ACCOUNT = 1101L;
  private static final Long CREDIT_ACCOUNT = 1202L;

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
    insertAccount(DEBIT_ACCOUNT, "1000-CASH", "ASSET");
    insertAccount(CREDIT_ACCOUNT, "2000-AP", "LIABILITY");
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
  void postsManualJournalAndReturnsDerivedBalancesThroughGraphql() {
    execute(
            """
            mutation {
              postManualJournal(input: {
                clientReference: "OPS-2026-001",
                debitAccountId: "1101",
                creditAccountId: "1202",
                amountMinor: 10000,
                currency: USD,
                effectiveDate: "2026-07-10",
                description: "Manual reclassification"
              }) {
                journal { id journalType businessReference entries { side baseAmountMinor } }
                correlationId
                replayed
              }
            }
            """)
        .path("postManualJournal.journal.entries")
        .entityList(Object.class)
        .hasSize(2);

    execute(
            """
            query {
              debit: accountBalance(accountId: "1101") { nativeBalanceMinor baseBalanceMinor }
              credit: accountBalance(accountId: "1202") { nativeBalanceMinor baseBalanceMinor }
              journals(first: 10) {
                edges { node { businessReference } }
                pageInfo { hasNextPage }
              }
            }
            """)
        .path("debit.nativeBalanceMinor")
        .entity(Long.class)
        .isEqualTo(10_000L)
        .path("credit.nativeBalanceMinor")
        .entity(Long.class)
        .isEqualTo(10_000L)
        .path("journals.edges")
        .entityList(Object.class)
        .hasSize(1);
  }

  private GraphQlTester.Response execute(String document) {
    return commandExecutor.executeWithinTenant(
        admin, () -> graphQlTester.document(document).execute());
  }

  private void insertAccount(Long id, String code, String accountType) {
    jdbcClient
        .sql(
            """
            insert into account_schema.account
              (id, tenant_id, code, name, account_type, purpose, currency, active, created_at, updated_at)
            values (:id, :tenantId, :code, :code, :accountType, 'GENERAL', 'USD', true, now(), now())
            """)
        .param("id", id)
        .param("tenantId", TENANT_ID)
        .param("code", code)
        .param("accountType", accountType)
        .update();
  }
}
