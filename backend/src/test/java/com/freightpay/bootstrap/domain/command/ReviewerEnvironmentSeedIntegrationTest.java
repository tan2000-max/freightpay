package com.freightpay.bootstrap.domain.command;

import static org.assertj.core.api.Assertions.assertThat;

import com.freightpay.common.command.CommandExecutor;
import com.freightpay.common.multitenant.TenantContext;
import com.freightpay.identity.domain.command.LoginCommand.LoginCommandData;
import com.freightpay.identity.domain.dto.LoginResult;
import com.freightpay.identity.domain.entity.Role;
import com.freightpay.identity.domain.entity.Tenant;
import com.freightpay.identity.domain.repository.AppUserRepository;
import com.freightpay.identity.domain.repository.TenantMembershipRepository;
import com.freightpay.identity.domain.repository.TenantRepository;
import com.freightpay.identity.domain.service.AuthService;
import com.freightpay.invoice.domain.entity.InvoiceState;
import com.freightpay.invoice.domain.repository.InvoiceRepository;
import com.freightpay.support.PostgresIntegrationTest;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

class ReviewerEnvironmentSeedIntegrationTest extends PostgresIntegrationTest {

  private static final String PASSWORD = "FreightPay!2026";
  private static final Set<String> COUNTED_TABLES =
      Set.of(
          "identity_schema.tenant",
          "identity_schema.app_user",
          "identity_schema.tenant_membership",
          "fx_schema.exchange_rate",
          "account_schema.account",
          "vendor_schema.vendor",
          "invoice_schema.invoice",
          "invoice_schema.invoice_line",
          "payment_schema.payment",
          "payment_schema.payment_application",
          "refund_schema.refund",
          "ledger_schema.journal",
          "ledger_schema.journal_entry",
          "audit_schema.audit_event");

  @Autowired private SeedReviewerEnvironmentCommand seedReviewerEnvironmentCommand;
  @Autowired private TenantRepository tenantRepository;
  @Autowired private AppUserRepository appUserRepository;
  @Autowired private TenantMembershipRepository tenantMembershipRepository;
  @Autowired private InvoiceRepository invoiceRepository;
  @Autowired private AuthService authService;
  @Autowired private CommandExecutor commandExecutor;
  @Autowired private JdbcClient jdbcClient;

  @BeforeEach
  void seedEnvironment() {
    seedReviewerEnvironmentCommand.execute(PASSWORD);
  }

  @Test
  void seedsTwoOrganizationsAndSixDistinctRoleUsers() {
    Tenant northstar =
        tenantRepository.findByPublicKeyAndActiveTrue("northstar-logistics").orElseThrow();
    Tenant maple =
        tenantRepository.findByPublicKeyAndActiveTrue("maple-freight-systems").orElseThrow();

    assertThat(tenantRepository.count()).isEqualTo(2);
    assertThat(appUserRepository.count()).isEqualTo(6);
    assertThat(northstar.getId()).isNotEqualTo(maple.getId());
    assertTenantSeed(northstar, "NS-");
    assertTenantSeed(maple, "MAP-");
  }

  @Test
  void aSecondExecutionDoesNotDuplicateIdentityOrFinancialHistory() {
    SeedCounts first = captureCounts();

    seedReviewerEnvironmentCommand.execute(PASSWORD);

    assertThat(captureCounts()).isEqualTo(first);
    assertThat(first.tenants()).isEqualTo(2);
    assertThat(first.users()).isEqualTo(6);
    assertThat(first.memberships()).isEqualTo(6);
    assertThat(first.invoices()).isEqualTo(8);
    assertThat(first.payments()).isEqualTo(4);
    assertThat(first.refunds()).isEqualTo(2);
  }

  @Test
  void stableTenantKeyRemainsTheBoundaryWhenAnExistingTenantIsInactive() {
    Tenant northstar =
        tenantRepository.findByPublicKeyAndActiveTrue("northstar-logistics").orElseThrow();
    northstar.setActive(false);
    tenantRepository.save(northstar);
    SeedCounts first = captureCounts();

    seedReviewerEnvironmentCommand.execute(PASSWORD);

    assertThat(captureCounts()).isEqualTo(first);
  }

  @ParameterizedTest
  @MethodSource("reviewerCredentials")
  void everyDocumentedCredentialHasOneExpectedMembership(ReviewerCredential credential) {
    LoginResult result =
        authService.login(
            LoginCommandData.builder().email(credential.email()).password(PASSWORD).build());

    assertThat(result.getMemberships())
        .singleElement()
        .satisfies(
            membership -> {
              assertThat(membership.getTenantName()).isEqualTo(credential.tenantName());
              assertThat(membership.getRole()).isEqualTo(credential.role().name());
            });
  }

  private void assertTenantSeed(Tenant tenant, String invoicePrefix) {
    commandExecutor.executeWithinTenant(
        TenantContext.builder().tenantId(tenant.getId()).build(),
        () -> {
          assertThat(tenantMembershipRepository.findAll())
              .extracting(membership -> membership.getRole())
              .containsExactlyInAnyOrder(Role.AP_ADMIN, Role.AP_OPERATOR, Role.AUDITOR);
          assertThat(invoiceRepository.findAll())
              .hasSize(4)
              .allSatisfy(
                  invoice -> assertThat(invoice.getInvoiceNumber()).startsWith(invoicePrefix));
          assertThat(invoiceRepository.findAll())
              .extracting(invoice -> invoice.getState())
              .containsExactlyInAnyOrder(
                  InvoiceState.DRAFT, InvoiceState.SENT, InvoiceState.SENT, InvoiceState.PAID);
          return null;
        });
  }

  private SeedCounts captureCounts() {
    return new SeedCounts(
        count("identity_schema.tenant"),
        count("identity_schema.app_user"),
        count("identity_schema.tenant_membership"),
        count("fx_schema.exchange_rate"),
        count("account_schema.account"),
        count("vendor_schema.vendor"),
        count("invoice_schema.invoice"),
        count("invoice_schema.invoice_line"),
        count("payment_schema.payment"),
        count("payment_schema.payment_application"),
        count("refund_schema.refund"),
        count("ledger_schema.journal"),
        count("ledger_schema.journal_entry"),
        count("audit_schema.audit_event"));
  }

  private long count(String table) {
    if (!COUNTED_TABLES.contains(table)) {
      throw new IllegalArgumentException("Unsupported test table");
    }
    return jdbcClient.sql("select count(*) from " + table).query(Long.class).single();
  }

  private static List<ReviewerCredential> reviewerCredentials() {
    return List.of(
        new ReviewerCredential("admin@northstar.test", "Northstar Logistics", Role.AP_ADMIN),
        new ReviewerCredential("operator@northstar.test", "Northstar Logistics", Role.AP_OPERATOR),
        new ReviewerCredential("auditor@northstar.test", "Northstar Logistics", Role.AUDITOR),
        new ReviewerCredential("admin@maplefreight.test", "Maple Freight Systems", Role.AP_ADMIN),
        new ReviewerCredential(
            "operator@maplefreight.test", "Maple Freight Systems", Role.AP_OPERATOR),
        new ReviewerCredential("auditor@maplefreight.test", "Maple Freight Systems", Role.AUDITOR));
  }

  private record ReviewerCredential(String email, String tenantName, Role role) {}

  private record SeedCounts(
      long tenants,
      long users,
      long memberships,
      long rates,
      long accounts,
      long vendors,
      long invoices,
      long invoiceLines,
      long payments,
      long applications,
      long refunds,
      long journals,
      long entries,
      long auditEvents) {}
}
