package com.freightpay.account.domain.command;

import com.freightpay.account.domain.entity.Account;
import com.freightpay.account.domain.entity.AccountPurpose;
import com.freightpay.account.domain.exception.AccountConflictException;
import com.freightpay.account.domain.exception.AccountNotFoundException;
import com.freightpay.account.domain.repository.AccountRepository;
import com.freightpay.audit.domain.command.RecordAuditEventCommand;
import com.freightpay.audit.domain.command.RecordAuditEventCommand.RecordAuditEventCommandData;
import com.freightpay.audit.domain.entity.AuditEvent;
import com.freightpay.common.dto.MutationResult;
import com.freightpay.common.multitenant.TenantContextThreadLocal;
import com.freightpay.identity.domain.exception.ForbiddenException;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class ArchiveAccountCommand {

  private final AccountRepository accountRepository;
  private final RecordAuditEventCommand recordAuditEventCommand;
  private final Clock clock;

  @Transactional
  public MutationResult<Account> execute(UUID accountId) {
    if (!TenantContextThreadLocal.requireTenantContext().getRoles().contains("AP_ADMIN")) {
      throw new ForbiddenException("Only AP Admin may archive accounts");
    }
    Account account =
        accountRepository
            .findById(accountId)
            .orElseThrow(() -> new AccountNotFoundException(accountId));
    if (account.getPurpose() == AccountPurpose.ACCOUNTS_PAYABLE && account.isActive()) {
      throw new AccountConflictException(
          "Accounts Payable control accounts cannot be archived without a replacement workflow");
    }

    boolean changed = account.isActive();
    if (changed) {
      account.setActive(false);
      account.setUpdatedAt(Instant.now(clock));
      accountRepository.save(account);
    }
    AuditEvent auditEvent =
        recordAuditEventCommand.execute(
            RecordAuditEventCommandData.builder()
                .action("ACCOUNT_ARCHIVED")
                .targetType("Account")
                .targetId(account.getId())
                .metadata(Map.of("changed", changed))
                .build());
    return new MutationResult<>(account, auditEvent.getCorrelationId());
  }
}
