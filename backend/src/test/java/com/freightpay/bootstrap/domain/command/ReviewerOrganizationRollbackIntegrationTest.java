package com.freightpay.bootstrap.domain.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.freightpay.bootstrap.domain.command.SeedReviewerOrganizationCommand.ReviewerIdentityData;
import com.freightpay.bootstrap.domain.command.SeedReviewerOrganizationCommand.SeedReviewerOrganizationCommandData;
import com.freightpay.common.command.CommandExecutor;
import com.freightpay.common.multitenant.TenantContext;
import com.freightpay.identity.domain.entity.Role;
import com.freightpay.identity.domain.repository.AppUserRepository;
import com.freightpay.identity.domain.repository.TenantRepository;
import com.freightpay.support.PostgresIntegrationTest;
import java.math.BigDecimal;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

class ReviewerOrganizationRollbackIntegrationTest extends PostgresIntegrationTest {

  @Autowired private SeedReviewerEnvironmentCommand seedReviewerEnvironmentCommand;
  @Autowired private SeedReviewerOrganizationCommand seedReviewerOrganizationCommand;
  @Autowired private TenantRepository tenantRepository;
  @Autowired private AppUserRepository appUserRepository;
  @Autowired private CommandExecutor commandExecutor;
  @Autowired private JdbcClient jdbcClient;

  @Test
  void failedFinancialSeedRollsBackTheCompleteOrganization() {
    SeedReviewerOrganizationCommandData data =
        seedReviewerEnvironmentCommand.northstarDefinition("FreightPay!2026");
    data.setPublicKey("rollback-logistics");
    data.setName("Rollback Logistics");
    data.setUsdCadRate(BigDecimal.ZERO);
    data.getIdentities()
        .forEach(
            identity ->
                identity.setEmail(identity.getRole().name().toLowerCase() + "@rollback.test"));
    ReviewerIdentityData admin =
        data.getIdentities().stream()
            .filter(identity -> identity.getRole() == Role.AP_ADMIN)
            .findFirst()
            .orElseThrow();
    TenantContext context =
        TenantContext.builder()
            .tenantId(data.getTenantId())
            .userId(admin.getUserId())
            .membershipId(admin.getMembershipId())
            .roles(Set.of(Role.AP_ADMIN.name()))
            .build();

    assertThatThrownBy(
            () ->
                commandExecutor.executeWithinTenant(
                    context,
                    () -> {
                      seedReviewerOrganizationCommand.execute(data);
                      return null;
                    }))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("Rate must be positive and fit DECIMAL(19,12)");

    assertThat(tenantRepository.findByPublicKeyAndActiveTrue("rollback-logistics")).isEmpty();
    assertThat(appUserRepository.count()).isZero();
    assertThat(count("identity_schema.tenant_membership")).isZero();
    assertThat(count("account_schema.account")).isZero();
    assertThat(count("vendor_schema.vendor")).isZero();
    assertThat(count("invoice_schema.invoice")).isZero();
    assertThat(count("payment_schema.payment")).isZero();
    assertThat(count("refund_schema.refund")).isZero();
    assertThat(count("ledger_schema.journal")).isZero();
  }

  private long count(String table) {
    Set<String> allowedTables =
        Set.of(
            "identity_schema.tenant_membership",
            "account_schema.account",
            "vendor_schema.vendor",
            "invoice_schema.invoice",
            "payment_schema.payment",
            "refund_schema.refund",
            "ledger_schema.journal");
    if (!allowedTables.contains(table)) {
      throw new IllegalArgumentException("Unsupported test table");
    }
    return jdbcClient.sql("select count(*) from " + table).query(Long.class).single();
  }
}
