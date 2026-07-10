package com.freightpay.account.domain.command;

import com.freightpay.account.domain.entity.Account;
import com.freightpay.account.domain.entity.AccountPurpose;
import com.freightpay.account.domain.entity.AccountType;
import com.freightpay.account.domain.exception.AccountConflictException;
import com.freightpay.account.domain.repository.AccountRepository;
import com.freightpay.audit.domain.command.RecordAuditEventCommand;
import com.freightpay.audit.domain.command.RecordAuditEventCommand.RecordAuditEventCommandData;
import com.freightpay.audit.domain.entity.AuditEvent;
import com.freightpay.common.dto.MutationResult;
import com.freightpay.common.idgen.IdGenerator;
import com.freightpay.common.money.Currency;
import com.freightpay.common.multitenant.TenantContext;
import com.freightpay.common.multitenant.TenantContextThreadLocal;
import com.freightpay.common.text.TextNormalizer;
import com.freightpay.common.validation.CommandValidator;
import com.freightpay.identity.domain.exception.ForbiddenException;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import lombok.Builder;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class CreateAccountCommand {

  private final AccountRepository accountRepository;
  private final IdGenerator<Long> idGenerator;
  private final RecordAuditEventCommand recordAuditEventCommand;
  private final CommandValidator commandValidator;
  private final Clock clock;

  @Transactional
  public MutationResult<Account> execute(CreateAccountCommandData data) {
    TenantContext tenantContext = TenantContextThreadLocal.requireTenantContext();
    if (!tenantContext.getRoles().contains("AP_ADMIN")) {
      throw new ForbiddenException("Only AP Admin may create accounts");
    }
    commandValidator.validate(data);

    String code = TextNormalizer.key(data.getCode());
    String name = TextNormalizer.display(data.getName());
    if (accountRepository.existsByCode(code)) {
      throw new AccountConflictException("Account code already exists");
    }
    if (data.getPurpose() == AccountPurpose.ACCOUNTS_PAYABLE) {
      if (data.getAccountType() != AccountType.LIABILITY) {
        throw new IllegalArgumentException("Accounts Payable purpose requires Liability type");
      }
      if (accountRepository.existsByPurposeAndCurrencyAndActiveTrue(
          AccountPurpose.ACCOUNTS_PAYABLE, data.getCurrency())) {
        throw new AccountConflictException(
            "An active Accounts Payable account already exists for this currency");
      }
    }

    Instant now = Instant.now(clock);
    Account account = new Account();
    account.setId(idGenerator.newId());
    account.setCode(code);
    account.setName(name);
    account.setAccountType(data.getAccountType());
    account.setPurpose(data.getPurpose());
    account.setCurrency(data.getCurrency());
    account.setActive(true);
    account.setCreatedAt(now);
    account.setUpdatedAt(now);
    Account saved = accountRepository.save(account);

    AuditEvent auditEvent =
        recordAuditEventCommand.execute(
            RecordAuditEventCommandData.builder()
                .action("ACCOUNT_CREATED")
                .targetType("Account")
                .targetId(saved.getId())
                .metadata(
                    Map.of(
                        "code", saved.getCode(),
                        "type", saved.getAccountType().name(),
                        "purpose", saved.getPurpose().name(),
                        "currency", saved.getCurrency().name()))
                .build());
    return new MutationResult<>(saved, auditEvent.getCorrelationId());
  }

  @Builder
  @Data
  public static class CreateAccountCommandData {
    @NotBlank
    @Size(max = 40)
    private String code;

    @NotBlank
    @Size(max = 160)
    private String name;

    @NotNull private AccountType accountType;
    @NotNull private AccountPurpose purpose;
    @NotNull private Currency currency;
  }
}
