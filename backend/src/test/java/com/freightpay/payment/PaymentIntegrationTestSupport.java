package com.freightpay.payment;

import com.freightpay.common.command.CommandExecutor;
import com.freightpay.common.money.Currency;
import com.freightpay.common.multitenant.TenantContext;
import com.freightpay.invoice.domain.command.CreateInvoiceDraftCommand;
import com.freightpay.invoice.domain.command.CreateInvoiceDraftCommand.CreateInvoiceDraftCommandData;
import com.freightpay.invoice.domain.command.CreateInvoiceDraftCommand.InvoiceLineData;
import com.freightpay.invoice.domain.command.SendInvoiceCommand;
import com.freightpay.invoice.domain.entity.Invoice;
import com.freightpay.payment.domain.command.ApplyPaymentCommand;
import com.freightpay.support.PostgresIntegrationTest;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

public abstract class PaymentIntegrationTestSupport extends PostgresIntegrationTest {

  protected static final Long TENANT_ID = 1001L;
  protected static final Long VENDOR_ID = 2002L;
  protected static final Long EXPENSE_CAD = 3003L;
  protected static final Long AP_CAD = 4004L;
  protected static final Long CASH_USD = 5005L;

  @Autowired protected CommandExecutor commandExecutor;
  @Autowired protected CreateInvoiceDraftCommand createInvoiceDraftCommand;
  @Autowired protected SendInvoiceCommand sendInvoiceCommand;
  @Autowired protected JdbcClient jdbcClient;

  protected Invoice sentInvoice;

  @BeforeEach
  void seedPaymentDependencies() {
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
            values (:id, :tenantId, 'Maple Carrier', 'MAPLE-1', 'MAPLE-1',
                    'ap@maple.test', 'CAD', 30, true, now(), now())
            """)
        .param("id", VENDOR_ID)
        .param("tenantId", TENANT_ID)
        .update();
    insertAccount(EXPENSE_CAD, "5000-FREIGHT", "EXPENSE", "GENERAL", "CAD");
    insertAccount(AP_CAD, "2000-AP-CAD", "LIABILITY", "ACCOUNTS_PAYABLE", "CAD");
    insertAccount(CASH_USD, "1000-CASH-USD", "ASSET", "GENERAL", "USD");
    jdbcClient
        .sql(
            """
            insert into fx_schema.exchange_rate
              (id, tenant_id, base_currency, quote_currency, rate, effective_date,
               created_at, correlation_id)
            values (6006, :tenantId, 'USD', 'CAD', 1.350000000000, '2026-07-10', now(), 6007)
            """)
        .param("tenantId", TENANT_ID)
        .update();

    Invoice draft =
        commandExecutor
            .executeWithinTenant(
                operator(),
                () ->
                    createInvoiceDraftCommand.execute(
                        CreateInvoiceDraftCommandData.builder()
                            .vendorId(VENDOR_ID)
                            .invoiceNumber("PAY-INV-1")
                            .invoiceDate(LocalDate.of(2026, 7, 10))
                            .dueDate(LocalDate.of(2026, 8, 9))
                            .invoiceCurrency(Currency.CAD)
                            .settlementCurrency(Currency.USD)
                            .lines(
                                List.of(
                                    InvoiceLineData.builder()
                                        .description("Linehaul")
                                        .quantity(new BigDecimal("1.0000"))
                                        .unitPriceMinor(13_500)
                                        .expenseAccountId(EXPENSE_CAD)
                                        .build()))
                            .build()))
            .getValue();
    sentInvoice =
        commandExecutor
            .executeWithinTenant(operator(), () -> sendInvoiceCommand.execute(draft.getId()))
            .getValue();
  }

  protected ApplyPaymentCommand.ApplyPaymentCommandData payment(
      String providerPaymentId, long amountMinor) {
    return ApplyPaymentCommand.ApplyPaymentCommandData.builder()
        .provider("FREIGHTPAY_DEMO")
        .providerPaymentId(providerPaymentId)
        .invoiceId(sentInvoice.getId())
        .sourceAccountId(CASH_USD)
        .amountMinor(amountMinor)
        .currency(Currency.USD)
        .occurredAt(Instant.parse("2026-07-10T10:30:00Z"))
        .build();
  }

  protected TenantContext operator() {
    return TenantContext.builder()
        .tenantId(TENANT_ID)
        .userId(7007L)
        .membershipId(8008L)
        .roles(Set.of("AP_OPERATOR"))
        .build();
  }

  private void insertAccount(Long id, String code, String type, String purpose, String currency) {
    jdbcClient
        .sql(
            """
            insert into account_schema.account
              (id, tenant_id, code, name, account_type, purpose, currency, active,
               created_at, updated_at)
            values (:id, :tenantId, :code, :code, :type, :purpose, :currency, true, now(), now())
            """)
        .param("id", id)
        .param("tenantId", TENANT_ID)
        .param("code", code)
        .param("type", type)
        .param("purpose", purpose)
        .param("currency", currency)
        .update();
  }
}
