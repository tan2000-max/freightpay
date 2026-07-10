package com.freightpay.account.infra.graphql;

import com.freightpay.account.domain.command.ArchiveAccountCommand;
import com.freightpay.account.domain.command.CreateAccountCommand;
import com.freightpay.account.domain.command.CreateAccountCommand.CreateAccountCommandData;
import com.freightpay.account.domain.entity.Account;
import com.freightpay.account.domain.query.AccountQueryService;
import com.freightpay.common.dto.MutationResult;
import com.freightpay.common.pagination.CursorConnection;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

@Controller
@RequiredArgsConstructor
public class AccountGraphqlController {

  private final AccountQueryService accountQueryService;
  private final CreateAccountCommand createAccountCommand;
  private final ArchiveAccountCommand archiveAccountCommand;

  @QueryMapping
  public CursorConnection<Account> accounts(
      @Argument Integer first, @Argument String after, @Argument Boolean active) {
    return accountQueryService.list(first, after, active);
  }

  @QueryMapping
  public Account account(@Argument UUID id) {
    return accountQueryService.find(id);
  }

  @MutationMapping
  public AccountPayload createAccount(@Argument("input") CreateAccountCommandData data) {
    MutationResult<Account> result = createAccountCommand.execute(data);
    return new AccountPayload(result.getValue(), result.getCorrelationId());
  }

  @MutationMapping
  public AccountPayload archiveAccount(@Argument UUID id) {
    MutationResult<Account> result = archiveAccountCommand.execute(id);
    return new AccountPayload(result.getValue(), result.getCorrelationId());
  }

  @Value
  public static class AccountPayload {
    Account account;
    UUID correlationId;
  }
}
