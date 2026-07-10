package com.freightpay.common.multitenant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.freightpay.audit.domain.command.RecordAuditEventCommand;
import com.freightpay.audit.domain.command.RecordAuditEventCommand.RecordAuditEventCommandData;
import com.freightpay.audit.domain.entity.AuditEvent;
import com.freightpay.audit.domain.repository.AuditEventRepository;
import com.freightpay.common.command.CommandExecutor;
import com.freightpay.support.PostgresIntegrationTest;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

class TenantIsolationIntegrationTest extends PostgresIntegrationTest {

  private static final UUID TENANT_A = UUID.fromString("10000000-0000-0000-0000-000000000001");
  private static final UUID TENANT_B = UUID.fromString("20000000-0000-0000-0000-000000000002");

  @Autowired private AuditEventRepository auditEventRepository;
  @Autowired private RecordAuditEventCommand recordAuditEventCommand;
  @Autowired private CommandExecutor commandExecutor;
  @Autowired private JdbcClient jdbcClient;
  @Autowired private TenantIdentifierResolver tenantIdentifierResolver;

  @BeforeEach
  void seedTenants() {
    jdbcClient.sql("delete from audit_schema.audit_event").update();
    jdbcClient.sql("delete from identity_schema.refresh_session").update();
    jdbcClient.sql("delete from identity_schema.tenant_membership").update();
    jdbcClient.sql("delete from identity_schema.app_user").update();
    jdbcClient.sql("delete from identity_schema.tenant").update();
    insertTenant(TENANT_A, "tenant-a", "America/Chicago", "USD");
    insertTenant(TENANT_B, "tenant-b", "America/Toronto", "CAD");
  }

  @Test
  void findByIdCannotCrossTenantBoundary() {
    UUID eventId =
        commandExecutor.executeWithinTenant(
            systemTenant(TENANT_A), () -> record("TENANT_PROBE", TENANT_A).getId());

    commandExecutor.executeWithinTenant(
        systemTenant(TENANT_B),
        () -> {
          assertThat(auditEventRepository.findById(eventId)).isEmpty();
          return null;
        });
  }

  @Test
  void eachTenantSeesOnlyItsRows() {
    commandExecutor.executeWithinTenant(
        systemTenant(TENANT_A), () -> record("VISIBLE_A", TENANT_A).getId());
    commandExecutor.executeWithinTenant(
        systemTenant(TENANT_B), () -> record("VISIBLE_B", TENANT_B).getId());

    commandExecutor.executeWithinTenant(
        systemTenant(TENANT_A),
        () -> {
          assertThat(auditEventRepository.findAll())
              .extracting(AuditEvent::getAction)
              .containsExactly("VISIBLE_A");
          return null;
        });
    commandExecutor.executeWithinTenant(
        systemTenant(TENANT_B),
        () -> {
          assertThat(auditEventRepository.findAll())
              .extracting(AuditEvent::getAction)
              .containsExactly("VISIBLE_B");
          return null;
        });
  }

  @Test
  void identifierDeletionCannotCrossTenantBoundary() {
    UUID eventId =
        commandExecutor.executeWithinTenant(
            systemTenant(TENANT_A), () -> record("KEEP_A", TENANT_A).getId());

    commandExecutor.executeWithinTenant(
        systemTenant(TENANT_B),
        () -> {
          auditEventRepository.deleteById(eventId);
          return null;
        });

    commandExecutor.executeWithinTenant(
        systemTenant(TENANT_A),
        () -> {
          assertThat(auditEventRepository.findById(eventId)).isPresent();
          return null;
        });
  }

  @Test
  void tenantContextIsClearedWhenCommandThrows() {
    assertThatThrownBy(
            () ->
                commandExecutor.executeWithinTenant(
                    systemTenant(TENANT_A),
                    () -> {
                      throw new IllegalStateException("boom");
                    }))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("boom");

    assertThat(TenantContextThreadLocal.getTenantContext()).isNull();
    assertThat(tenantIdentifierResolver.resolveCurrentTenantIdentifier())
        .isEqualTo(TenantIdentifierResolver.UNSCOPED_TENANT_ID);
  }

  @Test
  void rejectedNestedExecutionDoesNotEraseTheOuterTenant() {
    commandExecutor.executeWithinTenant(
        systemTenant(TENANT_A),
        () -> {
          assertThatThrownBy(
                  () -> commandExecutor.executeWithinTenant(systemTenant(TENANT_B), () -> null))
              .isInstanceOf(IllegalStateException.class)
              .hasMessage("Tenant context is already installed");

          assertThat(TenantContextThreadLocal.requireTenantContext().getTenantId())
              .isEqualTo(TENANT_A);
          assertThat(tenantIdentifierResolver.resolveCurrentTenantIdentifier()).isEqualTo(TENANT_A);
          return null;
        });
  }

  @Test
  void missingTenantIdentifierIsRejectedBeforeTheCommandRuns() {
    AtomicBoolean commandRan = new AtomicBoolean();

    assertThatThrownBy(
            () ->
                commandExecutor.executeWithinTenant(
                    TenantContext.builder().build(),
                    () -> {
                      commandRan.set(true);
                      return null;
                    }))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("Tenant identifier is required");

    assertThat(commandRan).isFalse();
    assertThat(TenantContextThreadLocal.getTenantContext()).isNull();
    assertThat(tenantIdentifierResolver.resolveCurrentTenantIdentifier())
        .isEqualTo(TenantIdentifierResolver.UNSCOPED_TENANT_ID);
  }

  @Test
  void rejectedNestedRootExecutionDoesNotEraseTheOuterTenant() {
    commandExecutor.executeWithinTenant(
        systemTenant(TENANT_A),
        () -> {
          assertThatThrownBy(() -> commandExecutor.executeAsRoot(() -> null))
              .isInstanceOf(IllegalStateException.class)
              .hasMessage("Tenant context is already installed");

          assertThat(TenantContextThreadLocal.requireTenantContext().getTenantId())
              .isEqualTo(TENANT_A);
          assertThat(tenantIdentifierResolver.resolveCurrentTenantIdentifier()).isEqualTo(TENANT_A);
          return null;
        });
  }

  private AuditEvent record(String action, UUID targetId) {
    return recordAuditEventCommand.execute(
        RecordAuditEventCommandData.builder()
            .action(action)
            .targetType("Tenant")
            .targetId(targetId)
            .metadata(Map.of())
            .build());
  }

  private TenantContext systemTenant(UUID tenantId) {
    return TenantContext.builder().tenantId(tenantId).roles(java.util.Set.of("SYSTEM")).build();
  }

  private void insertTenant(UUID id, String publicKey, String timeZone, String baseCurrency) {
    jdbcClient
        .sql(
            """
            insert into identity_schema.tenant (
                id, public_key, name, base_currency, time_zone, active, created_at, updated_at
            ) values (
                :id, :publicKey, :name, :baseCurrency, :timeZone, true, now(), now()
            )
            """)
        .param("id", id)
        .param("publicKey", publicKey)
        .param("name", publicKey)
        .param("baseCurrency", baseCurrency)
        .param("timeZone", timeZone)
        .update();
  }
}
