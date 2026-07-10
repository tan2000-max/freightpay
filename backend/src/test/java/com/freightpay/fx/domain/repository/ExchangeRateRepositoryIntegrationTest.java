package com.freightpay.fx.domain.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.freightpay.common.command.CommandExecutor;
import com.freightpay.common.multitenant.TenantContext;
import com.freightpay.fx.domain.command.CreateExchangeRateCommand;
import com.freightpay.fx.domain.command.CreateExchangeRateCommand.CreateExchangeRateCommandData;
import com.freightpay.fx.domain.exception.BackdatedExchangeRateException;
import com.freightpay.fx.domain.exception.ExchangeRateConflictException;
import com.freightpay.fx.domain.service.ExchangeRateSnapshot;
import com.freightpay.fx.domain.service.FxService;
import com.freightpay.identity.domain.exception.ForbiddenException;
import com.freightpay.support.PostgresIntegrationTest;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

class ExchangeRateRepositoryIntegrationTest extends PostgresIntegrationTest {

  private static final UUID TENANT_A = UUID.fromString("10000000-0000-0000-0000-000000000001");
  private static final UUID TENANT_B = UUID.fromString("20000000-0000-0000-0000-000000000002");

  @Autowired private CommandExecutor commandExecutor;
  @Autowired private CreateExchangeRateCommand createExchangeRateCommand;
  @Autowired private FxService fxService;
  @Autowired private JdbcClient jdbcClient;

  @BeforeEach
  void seedRates() {
    insertTenant(TENANT_A, "northstar");
    insertTenant(TENANT_B, "mapleline");
    insertRate(TENANT_A, "1.350000000000", LocalDate.of(2026, 7, 1));
    insertRate(TENANT_A, "1.400000000000", LocalDate.of(2026, 7, 10));
    insertRate(TENANT_B, "1.250000000000", LocalDate.of(2026, 7, 10));
  }

  @Test
  void selectsLatestEffectiveRateWithinTheCurrentTenant() {
    ExchangeRateSnapshot tenantA =
        commandExecutor.executeWithinTenant(
            systemTenant(TENANT_A), () -> fxService.snapshotFor(LocalDate.of(2026, 7, 12)));
    ExchangeRateSnapshot tenantB =
        commandExecutor.executeWithinTenant(
            systemTenant(TENANT_B), () -> fxService.snapshotFor(LocalDate.of(2026, 7, 12)));

    assertThat(tenantA.getRate()).isEqualByComparingTo("1.400000000000");
    assertThat(tenantA.getEffectiveDate()).isEqualTo(LocalDate.of(2026, 7, 10));
    assertThat(tenantB.getRate()).isEqualByComparingTo("1.250000000000");
  }

  @Test
  void onlyAdminCanCreateChronologicalUniqueRateVersions() {
    commandExecutor.executeWithinTenant(
        userTenant(TENANT_A, "AP_ADMIN"),
        () ->
            createExchangeRateCommand.execute(
                CreateExchangeRateCommandData.builder()
                    .rate(new BigDecimal("1.410000000000"))
                    .effectiveDate(LocalDate.of(2026, 7, 11))
                    .build()));

    assertThatThrownBy(
            () ->
                commandExecutor.executeWithinTenant(
                    userTenant(TENANT_A, "AP_ADMIN"),
                    () ->
                        createExchangeRateCommand.execute(
                            CreateExchangeRateCommandData.builder()
                                .rate(new BigDecimal("1.420000000000"))
                                .effectiveDate(LocalDate.of(2026, 7, 11))
                                .build())))
        .isInstanceOf(ExchangeRateConflictException.class);
    assertThatThrownBy(
            () ->
                commandExecutor.executeWithinTenant(
                    userTenant(TENANT_A, "AP_ADMIN"),
                    () ->
                        createExchangeRateCommand.execute(
                            CreateExchangeRateCommandData.builder()
                                .rate(new BigDecimal("1.300000000000"))
                                .effectiveDate(LocalDate.of(2026, 7, 9))
                                .build())))
        .isInstanceOf(BackdatedExchangeRateException.class);
    assertThatThrownBy(
            () ->
                commandExecutor.executeWithinTenant(
                    userTenant(TENANT_A, "AP_OPERATOR"),
                    () ->
                        createExchangeRateCommand.execute(
                            CreateExchangeRateCommandData.builder()
                                .rate(new BigDecimal("1.430000000000"))
                                .effectiveDate(LocalDate.of(2026, 7, 12))
                                .build())))
        .isInstanceOf(ForbiddenException.class);
  }

  private TenantContext systemTenant(UUID tenantId) {
    return TenantContext.builder().tenantId(tenantId).roles(java.util.Set.of("SYSTEM")).build();
  }

  private TenantContext userTenant(UUID tenantId, String role) {
    return TenantContext.builder()
        .tenantId(tenantId)
        .userId(UUID.fromString("30000000-0000-0000-0000-000000000003"))
        .roles(java.util.Set.of(role))
        .build();
  }

  private void insertTenant(UUID id, String publicKey) {
    jdbcClient
        .sql(
            """
            insert into identity_schema.tenant (
                id, public_key, name, base_currency, time_zone, active, created_at, updated_at
            ) values (
                :id, :publicKey, :publicKey, 'USD', 'America/Chicago', true, now(), now()
            )
            """)
        .param("id", id)
        .param("publicKey", publicKey)
        .update();
  }

  private void insertRate(UUID tenantId, String rate, LocalDate effectiveDate) {
    jdbcClient
        .sql(
            """
            insert into fx_schema.exchange_rate (
                id, tenant_id, base_currency, quote_currency, rate, effective_date,
                created_at, correlation_id
            ) values (
                :id, :tenantId, 'USD', 'CAD', :rate, :effectiveDate, now(), :correlationId
            )
            """)
        .param("id", UUID.randomUUID())
        .param("tenantId", tenantId)
        .param("rate", new java.math.BigDecimal(rate))
        .param("effectiveDate", effectiveDate)
        .param("correlationId", UUID.randomUUID())
        .update();
  }
}
