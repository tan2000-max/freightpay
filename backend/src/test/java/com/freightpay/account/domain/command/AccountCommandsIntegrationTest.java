package com.freightpay.account.domain.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.freightpay.account.domain.command.CreateAccountCommand.CreateAccountCommandData;
import com.freightpay.account.domain.entity.Account;
import com.freightpay.account.domain.entity.AccountPurpose;
import com.freightpay.account.domain.entity.AccountType;
import com.freightpay.account.domain.exception.AccountConflictException;
import com.freightpay.account.domain.exception.AccountNotPostableException;
import com.freightpay.account.domain.repository.AccountRepository;
import com.freightpay.account.domain.service.AccountService;
import com.freightpay.common.command.CommandExecutor;
import com.freightpay.common.money.Currency;
import com.freightpay.common.multitenant.TenantContext;
import com.freightpay.identity.domain.exception.ForbiddenException;
import com.freightpay.support.PostgresIntegrationTest;
import jakarta.persistence.EntityManager;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

class AccountCommandsIntegrationTest extends PostgresIntegrationTest {

  private static final UUID TENANT_A = UUID.fromString("10000000-0000-0000-0000-000000000001");
  private static final UUID TENANT_B = UUID.fromString("20000000-0000-0000-0000-000000000002");

  @Autowired private AccountRepository accountRepository;
  @Autowired private AccountService accountService;
  @Autowired private ArchiveAccountCommand archiveAccountCommand;
  @Autowired private CommandExecutor commandExecutor;
  @Autowired private CreateAccountCommand createAccountCommand;
  @Autowired private EntityManager entityManager;
  @Autowired private JdbcClient jdbcClient;
  @Autowired private TransactionTemplate transactionTemplate;

  @BeforeEach
  void seedTenants() {
    insertTenant(TENANT_A, "northstar", "USD");
    insertTenant(TENANT_B, "mapleline", "CAD");
  }

  @Test
  void normalizedAccountCodeIsUniqueWithinOnlyItsTenant() {
    Account first = create(TENANT_A, admin(TENANT_A), " cash-usd ", AccountType.ASSET);
    Account otherTenant = create(TENANT_B, admin(TENANT_B), "CASH-USD", AccountType.ASSET);

    assertThat(first.getCode()).isEqualTo("CASH-USD");
    assertThat(otherTenant.getCode()).isEqualTo("CASH-USD");
    assertThatThrownBy(() -> create(TENANT_A, admin(TENANT_A), "ＣＡＳＨ－ＵＳＤ", AccountType.ASSET))
        .isInstanceOf(AccountConflictException.class);
  }

  @Test
  void onlyAdminCanCreateOrArchiveAccounts() {
    assertThatThrownBy(() -> create(TENANT_A, operator(TENANT_A), "CASH-USD", AccountType.ASSET))
        .isInstanceOf(ForbiddenException.class);

    Account account = create(TENANT_A, admin(TENANT_A), "CASH-USD", AccountType.ASSET);
    assertThatThrownBy(
            () ->
                commandExecutor.executeWithinTenant(
                    operator(TENANT_A), () -> archiveAccountCommand.execute(account.getId())))
        .isInstanceOf(ForbiddenException.class);
  }

  @Test
  void archivedAccountRemainsVisibleButCannotReceiveNewPostings() {
    Account account = create(TENANT_A, admin(TENANT_A), "FUEL-EXP", AccountType.EXPENSE);

    commandExecutor.executeWithinTenant(
        admin(TENANT_A), () -> archiveAccountCommand.execute(account.getId()));

    commandExecutor.executeWithinTenant(
        admin(TENANT_A),
        () -> {
          assertThat(accountRepository.findById(account.getId()))
              .get()
              .extracting(Account::isActive)
              .isEqualTo(false);
          assertThatThrownBy(() -> accountService.requirePostable(account.getId(), Currency.USD))
              .isInstanceOf(AccountNotPostableException.class);
          return null;
        });
  }

  @Test
  void accountClassificationCannotChangeAfterCreation() {
    Account account = create(TENANT_A, admin(TENANT_A), "FUEL-EXP", AccountType.EXPENSE);

    commandExecutor.executeWithinTenant(
        admin(TENANT_A),
        () -> {
          transactionTemplate.executeWithoutResult(
              ignored -> {
                jdbcClient
                    .sql("update account_schema.account set first_entry_at = now() where id = :id")
                    .param("id", account.getId())
                    .update();
                Account persisted = accountRepository.findById(account.getId()).orElseThrow();
                persisted.setAccountType(AccountType.ASSET);
                persisted.setCurrency(Currency.CAD);
                accountRepository.saveAndFlush(persisted);
                entityManager.clear();

                Account reloaded = accountRepository.findById(account.getId()).orElseThrow();
                assertThat(reloaded.getAccountType()).isEqualTo(AccountType.EXPENSE);
                assertThat(reloaded.getCurrency()).isEqualTo(Currency.USD);
              });
          return null;
        });
  }

  @Test
  void accountsPayablePurposeRequiresOneLiabilityPerCurrency() {
    assertThatThrownBy(
            () ->
                create(
                    TENANT_A,
                    admin(TENANT_A),
                    "AP-USD",
                    AccountType.ASSET,
                    AccountPurpose.ACCOUNTS_PAYABLE))
        .isInstanceOf(IllegalArgumentException.class);

    create(
        TENANT_A,
        admin(TENANT_A),
        "AP-USD",
        AccountType.LIABILITY,
        AccountPurpose.ACCOUNTS_PAYABLE);
    assertThatThrownBy(
            () ->
                create(
                    TENANT_A,
                    admin(TENANT_A),
                    "AP-USD-2",
                    AccountType.LIABILITY,
                    AccountPurpose.ACCOUNTS_PAYABLE))
        .isInstanceOf(AccountConflictException.class);
  }

  private Account create(UUID tenantId, TenantContext actor, String code, AccountType accountType) {
    return create(tenantId, actor, code, accountType, AccountPurpose.GENERAL);
  }

  private Account create(
      UUID tenantId,
      TenantContext actor,
      String code,
      AccountType accountType,
      AccountPurpose purpose) {
    return commandExecutor
        .executeWithinTenant(
            actor,
            () ->
                createAccountCommand.execute(
                    CreateAccountCommandData.builder()
                        .code(code)
                        .name(code)
                        .accountType(accountType)
                        .purpose(purpose)
                        .currency(Currency.USD)
                        .build()))
        .getValue();
  }

  private void insertTenant(UUID tenantId, String publicKey, String baseCurrency) {
    jdbcClient
        .sql(
            """
            insert into identity_schema.tenant
              (id, public_key, name, base_currency, time_zone, active, created_at, updated_at)
            values (:id, :publicKey, :name, :baseCurrency, 'America/Chicago', true, now(), now())
            """)
        .param("id", tenantId)
        .param("publicKey", publicKey)
        .param("name", publicKey)
        .param("baseCurrency", baseCurrency)
        .update();
  }

  private TenantContext admin(UUID tenantId) {
    return actor(tenantId, "AP_ADMIN");
  }

  private TenantContext operator(UUID tenantId) {
    return actor(tenantId, "AP_OPERATOR");
  }

  private TenantContext actor(UUID tenantId, String role) {
    return TenantContext.builder()
        .tenantId(tenantId)
        .userId(UUID.randomUUID())
        .membershipId(UUID.randomUUID())
        .roles(Set.of(role))
        .build();
  }
}
