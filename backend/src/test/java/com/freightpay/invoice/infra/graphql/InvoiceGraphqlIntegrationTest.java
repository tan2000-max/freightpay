package com.freightpay.invoice.infra.graphql;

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

class InvoiceGraphqlIntegrationTest extends PostgresIntegrationTest {

  private static final Long TENANT_ID = 1001L;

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
    jdbcClient
        .sql(
            """
            insert into vendor_schema.vendor
              (id, tenant_id, name, external_reference, external_reference_normalized,
               remittance_email, default_currency, default_payment_terms_days, active,
               created_at, updated_at)
            values (2002, :tenantId, 'Maple Carrier', 'MAPLE-1', 'MAPLE-1',
                    'ap@maple.test', 'CAD', 30, true, now(), now())
            """)
        .param("tenantId", TENANT_ID)
        .update();
    insertAccount(3003L, "5000-FREIGHT", "EXPENSE", "GENERAL");
    insertAccount(4004L, "2000-AP-CAD", "LIABILITY", "ACCOUNTS_PAYABLE");
    jdbcClient
        .sql(
            """
            insert into fx_schema.exchange_rate
              (id, tenant_id, base_currency, quote_currency, rate, effective_date,
               created_at, correlation_id)
            values (5005, :tenantId, 'USD', 'CAD', 1.350000000000, '2026-07-10', now(), 5006)
            """)
        .param("tenantId", TENANT_ID)
        .update();
    graphQlTester = ExecutionGraphQlServiceTester.create(executionGraphQlService);
    admin =
        TenantContext.builder()
            .tenantId(TENANT_ID)
            .userId(6006L)
            .membershipId(7007L)
            .roles(Set.of("AP_ADMIN"))
            .build();
  }

  @Test
  void createsSendsAndReadsInvoiceThroughTypedGraphql() {
    String invoiceId =
        execute(
                """
                mutation {
                  createInvoiceDraft(input: {
                    vendorId: "2002",
                    invoiceNumber: "INV-GQL-1",
                    invoiceDate: "2026-07-10",
                    dueDate: "2026-08-09",
                    invoiceCurrency: CAD,
                    settlementCurrency: USD,
                    notes: "Linehaul services",
                    lines: [{
                      description: "Linehaul",
                      quantity: 1.0000,
                      unitPriceMinor: 13500,
                      expenseAccountId: "3003"
                    }]
                  }) {
                    invoice { id status invoiceTotalMinor lines { lineTotalMinor } }
                    correlationId
                  }
                }
                """)
            .path("createInvoiceDraft.invoice.status")
            .entity(String.class)
            .isEqualTo("DRAFT")
            .path("createInvoiceDraft.invoice.lines")
            .entityList(Object.class)
            .hasSize(1)
            .path("createInvoiceDraft.invoice.id")
            .entity(String.class)
            .get();

    execute(
            """
            mutation($id: ID!) {
              sendInvoice(id: $id) {
                invoice {
                  id status settlementTotalMinor baseTotalMinor rateValue
                  lines { lineTotalMinor baseAmountMinor }
                }
                correlationId
              }
            }
            """,
            "id",
            invoiceId)
        .path("sendInvoice.invoice.status")
        .entity(String.class)
        .isEqualTo("SENT")
        .path("sendInvoice.invoice.settlementTotalMinor")
        .entity(Long.class)
        .isEqualTo(10_000L)
        .path("sendInvoice.invoice.lines[0].baseAmountMinor")
        .entity(Long.class)
        .isEqualTo(10_000L);

    execute(
            """
            query {
              invoices(first: 10, status: SENT) {
                edges { cursor node { id invoiceNumber status } }
                pageInfo { hasNextPage endCursor }
              }
            }
            """)
        .path("invoices.edges")
        .entityList(Object.class)
        .hasSize(1);
  }

  private GraphQlTester.Response execute(String document) {
    return commandExecutor.executeWithinTenant(
        admin, () -> graphQlTester.document(document).execute());
  }

  private GraphQlTester.Response execute(String document, String variable, Object value) {
    return commandExecutor.executeWithinTenant(
        admin, () -> graphQlTester.document(document).variable(variable, value).execute());
  }

  private void insertAccount(Long id, String code, String type, String purpose) {
    jdbcClient
        .sql(
            """
            insert into account_schema.account
              (id, tenant_id, code, name, account_type, purpose, currency, active, created_at, updated_at)
            values (:id, :tenantId, :code, :code, :type, :purpose, 'CAD', true, now(), now())
            """)
        .param("id", id)
        .param("tenantId", TENANT_ID)
        .param("code", code)
        .param("type", type)
        .param("purpose", purpose)
        .update();
  }
}
