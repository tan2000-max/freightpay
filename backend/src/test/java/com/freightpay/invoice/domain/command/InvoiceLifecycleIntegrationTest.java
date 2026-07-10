package com.freightpay.invoice.domain.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.freightpay.common.command.CommandExecutor;
import com.freightpay.common.money.Currency;
import com.freightpay.common.multitenant.TenantContext;
import com.freightpay.invoice.domain.command.CreateInvoiceDraftCommand.CreateInvoiceDraftCommandData;
import com.freightpay.invoice.domain.command.CreateInvoiceDraftCommand.InvoiceLineData;
import com.freightpay.invoice.domain.entity.Invoice;
import com.freightpay.invoice.domain.entity.InvoiceState;
import com.freightpay.invoice.domain.exception.InvoiceConflictException;
import com.freightpay.invoice.domain.exception.InvoiceImmutableException;
import com.freightpay.ledger.domain.repository.JournalEntryRepository;
import com.freightpay.support.PostgresIntegrationTest;
import jakarta.validation.ConstraintViolationException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

class InvoiceLifecycleIntegrationTest extends PostgresIntegrationTest {

  private static final Long TENANT_ID = 1001L;
  private static final Long VENDOR_ID = 2002L;
  private static final Long EXPENSE_CAD = 3003L;
  private static final Long AP_CAD = 4004L;

  @Autowired private CommandExecutor commandExecutor;
  @Autowired private CreateInvoiceDraftCommand createInvoiceDraftCommand;
  @Autowired private JdbcClient jdbcClient;
  @Autowired private JournalEntryRepository journalEntryRepository;
  @Autowired private SendInvoiceCommand sendInvoiceCommand;
  @Autowired private UpdateInvoiceDraftCommand updateInvoiceDraftCommand;

  @BeforeEach
  void seedInvoiceDependencies() {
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
    insertAccount(EXPENSE_CAD, "5000-FREIGHT", "EXPENSE", "GENERAL");
    insertAccount(AP_CAD, "2000-AP-CAD", "LIABILITY", "ACCOUNTS_PAYABLE");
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
  }

  @Test
  void invoiceNumberIsNormalizedAndUniquePerVendor() {
    Invoice invoice = create("  inv-100  ");
    assertThat(invoice.getInvoiceNumberNormalized()).isEqualTo("INV-100");

    assertThatThrownBy(() -> create("ＩＮＶ－１００")).isInstanceOf(InvoiceConflictException.class);
  }

  @Test
  void sendLocksSnapshotsAndPostsOneBalancedJournal() {
    Invoice draft = create("INV-101");

    Invoice sent =
        commandExecutor
            .executeWithinTenant(admin(), () -> sendInvoiceCommand.execute(draft.getId()))
            .getValue();

    assertThat(sent.getState()).isEqualTo(InvoiceState.SENT);
    assertThat(sent.getInvoiceTotalMinor()).isEqualTo(13_500);
    assertThat(sent.getSettlementTotalMinor()).isEqualTo(10_000);
    assertThat(sent.getBaseTotalMinor()).isEqualTo(10_000);
    assertThat(sent.getRateValue()).isEqualByComparingTo("1.350000000000");
    assertThat(sent.getVendorNameSnapshot()).isEqualTo("Maple Carrier");
    assertThat(
            commandExecutor.executeWithinTenant(
                admin(),
                () ->
                    journalEntryRepository.findByJournalIdOrderBySequenceAsc(sent.getJournalId())))
        .extracting(entry -> entry.getBaseAmountMinor())
        .containsExactlyInAnyOrder(10_000L, 10_000L);

    Invoice replay =
        commandExecutor
            .executeWithinTenant(admin(), () -> sendInvoiceCommand.execute(draft.getId()))
            .getValue();
    assertThat(replay.getJournalId()).isEqualTo(sent.getJournalId());
    assertThatThrownBy(
            () ->
                commandExecutor.executeWithinTenant(
                    admin(), () -> updateInvoiceDraftCommand.execute(updateData(draft.getId()))))
        .isInstanceOf(InvoiceImmutableException.class);
  }

  @Test
  void invalidDatesAndLineAmountsAreRejected() {
    CreateInvoiceDraftCommandData invalidDates = draftData("INV-102");
    invalidDates.setDueDate(LocalDate.of(2026, 7, 9));
    assertThatThrownBy(
            () ->
                commandExecutor.executeWithinTenant(
                    admin(), () -> createInvoiceDraftCommand.execute(invalidDates)))
        .isInstanceOf(IllegalArgumentException.class);

    CreateInvoiceDraftCommandData zeroQuantity = draftData("INV-103");
    zeroQuantity.getLines().getFirst().setQuantity(BigDecimal.ZERO);
    assertThatThrownBy(
            () ->
                commandExecutor.executeWithinTenant(
                    admin(), () -> createInvoiceDraftCommand.execute(zeroQuantity)))
        .isInstanceOf(ConstraintViolationException.class);
  }

  private Invoice create(String invoiceNumber) {
    return commandExecutor
        .executeWithinTenant(
            admin(), () -> createInvoiceDraftCommand.execute(draftData(invoiceNumber)))
        .getValue();
  }

  private CreateInvoiceDraftCommandData draftData(String invoiceNumber) {
    return CreateInvoiceDraftCommandData.builder()
        .vendorId(VENDOR_ID)
        .invoiceNumber(invoiceNumber)
        .invoiceDate(LocalDate.of(2026, 7, 10))
        .dueDate(LocalDate.of(2026, 8, 9))
        .invoiceCurrency(Currency.CAD)
        .settlementCurrency(Currency.USD)
        .notes("Linehaul services")
        .lines(
            List.of(
                InvoiceLineData.builder()
                    .description("Linehaul")
                    .quantity(new BigDecimal("1.0000"))
                    .unitPriceMinor(13_500)
                    .expenseAccountId(EXPENSE_CAD)
                    .build()))
        .build();
  }

  private UpdateInvoiceDraftCommand.UpdateInvoiceDraftCommandData updateData(Long invoiceId) {
    CreateInvoiceDraftCommandData draft = draftData("INV-101");
    return UpdateInvoiceDraftCommand.UpdateInvoiceDraftCommandData.builder()
        .invoiceId(invoiceId)
        .vendorId(draft.getVendorId())
        .invoiceNumber(draft.getInvoiceNumber())
        .invoiceDate(draft.getInvoiceDate())
        .dueDate(draft.getDueDate())
        .invoiceCurrency(draft.getInvoiceCurrency())
        .settlementCurrency(draft.getSettlementCurrency())
        .notes("Changed")
        .lines(draft.getLines())
        .build();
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

  private TenantContext admin() {
    return TenantContext.builder()
        .tenantId(TENANT_ID)
        .userId(6006L)
        .membershipId(7007L)
        .roles(Set.of("AP_ADMIN"))
        .build();
  }
}
