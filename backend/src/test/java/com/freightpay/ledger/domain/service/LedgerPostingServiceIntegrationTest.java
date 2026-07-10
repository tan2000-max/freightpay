package com.freightpay.ledger.domain.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.freightpay.common.command.CommandExecutor;
import com.freightpay.common.money.Currency;
import com.freightpay.common.multitenant.TenantContext;
import com.freightpay.ledger.domain.entity.EntrySide;
import com.freightpay.ledger.domain.entity.Journal;
import com.freightpay.ledger.domain.entity.JournalType;
import com.freightpay.ledger.domain.exception.UnbalancedJournalException;
import com.freightpay.ledger.domain.repository.JournalEntryRepository;
import com.freightpay.ledger.domain.repository.JournalRepository;
import com.freightpay.support.PostgresIntegrationTest;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;

class LedgerPostingServiceIntegrationTest extends PostgresIntegrationTest {

  private static final Long TENANT_ID = 1001L;
  private static final Long DEBIT_ACCOUNT = 1101L;
  private static final Long CREDIT_ACCOUNT = 1202L;

  @Autowired private CommandExecutor commandExecutor;
  @Autowired private JdbcClient jdbcClient;
  @Autowired private JournalEntryRepository journalEntryRepository;
  @Autowired private JournalRepository journalRepository;
  @Autowired private LedgerPostingService ledgerPostingService;

  @BeforeEach
  void seedLedgerAccounts() {
    jdbcClient
        .sql(
            """
            insert into identity_schema.tenant
              (id, public_key, name, base_currency, time_zone, active, created_at, updated_at)
            values (:id, 'northstar', 'Northstar', 'USD', 'America/Chicago', true, now(), now())
            """)
        .param("id", TENANT_ID)
        .update();
    insertAccount(DEBIT_ACCOUNT, "1000-CASH", "ASSET", "USD", true);
    insertAccount(CREDIT_ACCOUNT, "2000-AP", "LIABILITY", "USD", true);
  }

  @Test
  void rejectsUnbalancedBaseAmountsWithoutWritingHistory() {
    PostingDraft draft =
        draft(
            "UNBALANCED-1",
            line(DEBIT_ACCOUNT, EntrySide.DEBIT, 10_000, 10_000),
            line(CREDIT_ACCOUNT, EntrySide.CREDIT, 10_000, 9_999));

    assertThatThrownBy(() -> post(draft)).isInstanceOf(UnbalancedJournalException.class);
    assertThat(postedJournalCount()).isZero();
  }

  @Test
  void persistsBalancedEntriesAndMarksAccountsAsUsed() {
    Journal journal =
        post(
            draft(
                "BALANCED-1",
                line(DEBIT_ACCOUNT, EntrySide.DEBIT, 10_000, 10_000),
                line(CREDIT_ACCOUNT, EntrySide.CREDIT, 10_000, 10_000)));

    assertThat(
            commandExecutor.executeWithinTenant(
                admin(),
                () -> journalEntryRepository.findByJournalIdOrderBySequenceAsc(journal.getId())))
        .extracting(entry -> entry.getBaseAmountMinor())
        .containsExactly(10_000L, 10_000L);
    assertThat(
            jdbcClient
                .sql("select first_entry_at is not null from account_schema.account where id = :id")
                .param("id", DEBIT_ACCOUNT)
                .query(Boolean.class)
                .single())
        .isTrue();
  }

  @Test
  void databaseRejectsJournalAndEntryMutation() {
    Journal journal =
        post(
            draft(
                "IMMUTABLE-1",
                line(DEBIT_ACCOUNT, EntrySide.DEBIT, 10_000, 10_000),
                line(CREDIT_ACCOUNT, EntrySide.CREDIT, 10_000, 10_000)));

    assertThatThrownBy(
            () ->
                jdbcClient
                    .sql("update ledger_schema.journal set description = 'changed' where id = :id")
                    .param("id", journal.getId())
                    .update())
        .isInstanceOf(DataAccessException.class);
    assertThatThrownBy(
            () ->
                jdbcClient
                    .sql("delete from ledger_schema.journal_entry where journal_id = :id")
                    .param("id", journal.getId())
                    .update())
        .isInstanceOf(DataAccessException.class);
  }

  private Journal post(PostingDraft draft) {
    return commandExecutor.executeWithinTenant(admin(), () -> ledgerPostingService.post(draft));
  }

  private long postedJournalCount() {
    return commandExecutor.executeWithinTenant(admin(), journalRepository::count);
  }

  private PostingDraft draft(String reference, PostingLine... lines) {
    return PostingDraft.builder()
        .journalType(JournalType.MANUAL)
        .businessReference(reference)
        .effectiveDate(LocalDate.of(2026, 7, 10))
        .description("Ledger test")
        .baseCurrency(Currency.USD)
        .lines(List.of(lines))
        .build();
  }

  private PostingLine line(Long accountId, EntrySide side, long nativeAmount, long baseAmount) {
    return PostingLine.builder()
        .accountId(accountId)
        .side(side)
        .nativeAmountMinor(nativeAmount)
        .nativeCurrency(Currency.USD)
        .baseAmountMinor(baseAmount)
        .baseCurrency(Currency.USD)
        .build();
  }

  private void insertAccount(
      Long id, String code, String accountType, String currency, boolean active) {
    jdbcClient
        .sql(
            """
            insert into account_schema.account
              (id, tenant_id, code, name, account_type, purpose, currency, active, created_at, updated_at)
            values (:id, :tenantId, :code, :code, :accountType, 'GENERAL', :currency, :active, now(), now())
            """)
        .param("id", id)
        .param("tenantId", TENANT_ID)
        .param("code", code)
        .param("accountType", accountType)
        .param("currency", currency)
        .param("active", active)
        .update();
  }

  private TenantContext admin() {
    return TenantContext.builder()
        .tenantId(TENANT_ID)
        .userId(3003L)
        .membershipId(4004L)
        .roles(Set.of("AP_ADMIN"))
        .build();
  }
}
