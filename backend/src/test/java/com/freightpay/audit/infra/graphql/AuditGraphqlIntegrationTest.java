package com.freightpay.audit.infra.graphql;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.freightpay.audit.domain.command.RecordAuditEventCommand;
import com.freightpay.audit.domain.command.RecordAuditEventCommand.RecordAuditEventCommandData;
import com.freightpay.common.command.CommandExecutor;
import com.freightpay.common.multitenant.TenantContext;
import com.freightpay.support.PostgresIntegrationTest;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.graphql.ExecutionGraphQlService;
import org.springframework.graphql.test.tester.ExecutionGraphQlServiceTester;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.jdbc.core.simple.JdbcClient;

class AuditGraphqlIntegrationTest extends PostgresIntegrationTest {

  @Autowired private CommandExecutor commandExecutor;
  @Autowired private ExecutionGraphQlService executionGraphQlService;
  @Autowired private JdbcClient jdbcClient;
  @Autowired private RecordAuditEventCommand recordAuditEventCommand;

  private GraphQlTester graphQlTester;
  private TenantContext admin;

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
    admin =
        TenantContext.builder()
            .tenantId(1001L)
            .userId(2002L)
            .membershipId(3003L)
            .roles(Set.of("AP_ADMIN"))
            .build();
  }

  @Test
  void auditHistoryIsCursorReadableAndDatabaseAppendOnly() {
    Long eventId =
        commandExecutor
            .executeWithinTenant(
                admin,
                () ->
                    recordAuditEventCommand.execute(
                        RecordAuditEventCommandData.builder()
                            .action("TEST_ACTION")
                            .targetType("TestTarget")
                            .targetId(4004L)
                            .metadata(Map.of("safe", true))
                            .build()))
            .getId();

    commandExecutor
        .executeWithinTenant(
            admin,
            () ->
                graphQlTester
                    .document(
                        """
                        query {
                          auditEvents(first: 10) {
                            edges { cursor node { action targetType metadataJson correlationId } }
                            pageInfo { hasNextPage endCursor }
                          }
                        }
                        """)
                    .execute())
        .path("auditEvents.edges")
        .entityList(Object.class)
        .hasSize(1);

    assertThatThrownBy(
            () ->
                jdbcClient
                    .sql("update audit_schema.audit_event set action = 'TAMPERED' where id = :id")
                    .param("id", eventId)
                    .update())
        .isInstanceOf(DataAccessException.class);
  }
}
