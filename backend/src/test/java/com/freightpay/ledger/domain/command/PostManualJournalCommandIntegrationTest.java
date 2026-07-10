package com.freightpay.ledger.domain.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.freightpay.common.command.CommandExecutor;
import com.freightpay.common.money.Currency;
import com.freightpay.common.multitenant.TenantContext;
import com.freightpay.identity.domain.exception.ForbiddenException;
import com.freightpay.ledger.domain.command.PostManualJournalCommand.PostManualJournalCommandData;
import com.freightpay.ledger.domain.dto.AccountBalance;
import com.freightpay.ledger.domain.dto.ManualJournalResult;
import com.freightpay.ledger.domain.exception.IdempotencyConflictException;
import com.freightpay.ledger.domain.query.LedgerQueryService;
import com.freightpay.ledger.domain.repository.JournalEntryRepository;
import com.freightpay.ledger.domain.repository.JournalRepository;
import com.freightpay.support.PostgresIntegrationTest;
import java.time.LocalDate;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

class PostManualJournalCommandIntegrationTest extends PostgresIntegrationTest {

  private static final Long TENANT_ID = 1001L;
  private static final Long CASH_USD = 1101L;
  private static final Long AP_USD = 1202L;
  private static final Long CASH_CAD = 1303L;

  @Autowired private CommandExecutor commandExecutor;
  @Autowired private JdbcClient jdbcClient;
  @Autowired private JournalEntryRepository journalEntryRepository;
  @Autowired private JournalRepository journalRepository;
  @Autowired private LedgerQueryService ledgerQueryService;
  @Autowired private PostManualJournalCommand postManualJournalCommand;

  @BeforeEach
  void seedLedger() {
    jdbcClient
        .sql(
            """
            insert into identity_schema.tenant
              (id, public_key, name, base_currency, time_zone, active, created_at, updated_at)
            values (:id, 'northstar', 'Northstar', 'USD', 'America/Chicago', true, now(), now())
            """)
        .param("id", TENANT_ID)
        .update();
    insertAccount(CASH_USD, "1000-CASH-USD", "ASSET", "USD");
    insertAccount(AP_USD, "2000-AP-USD", "LIABILITY", "USD");
    insertAccount(CASH_CAD, "1010-CASH-CAD", "ASSET", "CAD");
    jdbcClient
        .sql(
            """
            insert into fx_schema.exchange_rate
              (id, tenant_id, base_currency, quote_currency, rate, effective_date, created_at, correlation_id)
            values (:id, :tenantId, 'USD', 'CAD', 1.350000000000, '2026-07-10', now(), :correlationId)
            """)
        .param("id", 9009L)
        .param("tenantId", TENANT_ID)
        .param("correlationId", 9010L)
        .update();
  }

  @Test
  void identicalClientReferenceReplaysButChangedPayloadConflicts() {
    ManualJournalResult first = post(admin(), command("OPS-2026-001", 10_000, Currency.USD));
    ManualJournalResult replay = post(admin(), command("OPS-2026-001", 10_000, Currency.USD));

    assertThat(replay.getJournal().getId()).isEqualTo(first.getJournal().getId());
    assertThat(replay.isReplayed()).isTrue();
    assertThat(journalCount()).isOne();
    assertThatThrownBy(() -> post(admin(), command("OPS-2026-001", 10_001, Currency.USD)))
        .isInstanceOf(IdempotencyConflictException.class);
  }

  @Test
  void onlyAdminCanPostAndEffectiveDateCannotBeInTheFuture() {
    assertThatThrownBy(() -> post(operator(), command("OPS-2026-001", 10_000, Currency.USD)))
        .isInstanceOf(ForbiddenException.class);
    PostManualJournalCommandData future = command("OPS-2026-002", 10_000, Currency.USD);
    future.setEffectiveDate(LocalDate.of(2026, 7, 11));
    assertThatThrownBy(() -> post(admin(), future)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void foreignCurrencyJournalUsesDailyRateForExactSharedBaseAmount() {
    PostManualJournalCommandData command = command("OPS-CAD-001", 13_500, Currency.CAD);
    command.setDebitAccountId(CASH_CAD);
    command.setCreditAccountId(CASH_CAD);

    assertThatThrownBy(() -> post(admin(), command)).isInstanceOf(IllegalArgumentException.class);

    command.setCreditAccountId(1404L);
    insertAccount(command.getCreditAccountId(), "2010-CAD-LIABILITY", "LIABILITY", "CAD");
    ManualJournalResult result = post(admin(), command);

    assertThat(
            journalEntryRepository.findByJournalIdOrderBySequenceAsc(result.getJournal().getId()))
        .allSatisfy(
            entry -> {
              assertThat(entry.getBaseAmountMinor()).isEqualTo(10_000);
              assertThat(entry.getRateVersionId()).isNotNull();
            });
  }

  @Test
  void balancesAreDerivedUsingTheAccountsNormalSide() {
    post(admin(), command("OPS-2026-001", 10_000, Currency.USD));

    AccountBalance cash = balance(CASH_USD);
    AccountBalance payable = balance(AP_USD);
    assertThat(cash.getNativeBalanceMinor()).isEqualTo(10_000);
    assertThat(payable.getNativeBalanceMinor()).isEqualTo(10_000);
  }

  private ManualJournalResult post(TenantContext actor, PostManualJournalCommandData data) {
    return commandExecutor.executeWithinTenant(actor, () -> postManualJournalCommand.execute(data));
  }

  private AccountBalance balance(Long accountId) {
    return commandExecutor.executeWithinTenant(
        admin(), () -> ledgerQueryService.balance(accountId));
  }

  private long journalCount() {
    return commandExecutor.executeWithinTenant(admin(), journalRepository::count);
  }

  private PostManualJournalCommandData command(
      String clientReference, long amountMinor, Currency currency) {
    return PostManualJournalCommandData.builder()
        .clientReference(clientReference)
        .debitAccountId(CASH_USD)
        .creditAccountId(AP_USD)
        .amountMinor(amountMinor)
        .currency(currency)
        .effectiveDate(LocalDate.of(2026, 7, 10))
        .description("Manual reclassification")
        .build();
  }

  private void insertAccount(Long id, String code, String accountType, String currency) {
    jdbcClient
        .sql(
            """
            insert into account_schema.account
              (id, tenant_id, code, name, account_type, purpose, currency, active, created_at, updated_at)
            values (:id, :tenantId, :code, :code, :accountType, 'GENERAL', :currency, true, now(), now())
            """)
        .param("id", id)
        .param("tenantId", TENANT_ID)
        .param("code", code)
        .param("accountType", accountType)
        .param("currency", currency)
        .update();
  }

  private TenantContext admin() {
    return actor("AP_ADMIN");
  }

  private TenantContext operator() {
    return actor("AP_OPERATOR");
  }

  private TenantContext actor(String role) {
    return TenantContext.builder()
        .tenantId(TENANT_ID)
        .userId(3003L)
        .membershipId(4004L)
        .roles(Set.of(role))
        .build();
  }
}
