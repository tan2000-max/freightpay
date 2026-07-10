package com.freightpay.ledger.infra.graphql;

import com.freightpay.common.pagination.CursorConnection;
import com.freightpay.ledger.domain.command.PostManualJournalCommand;
import com.freightpay.ledger.domain.command.PostManualJournalCommand.PostManualJournalCommandData;
import com.freightpay.ledger.domain.dto.AccountBalance;
import com.freightpay.ledger.domain.dto.ManualJournalResult;
import com.freightpay.ledger.domain.entity.Journal;
import com.freightpay.ledger.domain.entity.JournalEntry;
import com.freightpay.ledger.domain.query.JournalQueryService;
import com.freightpay.ledger.domain.query.LedgerQueryService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.stereotype.Controller;

@Controller
@RequiredArgsConstructor
public class LedgerGraphqlController {

  private final PostManualJournalCommand postManualJournalCommand;
  private final JournalQueryService journalQueryService;
  private final LedgerQueryService ledgerQueryService;

  @QueryMapping
  public CursorConnection<Journal> journals(@Argument Integer first, @Argument String after) {
    return journalQueryService.list(first, after);
  }

  @QueryMapping
  public Journal journal(@Argument Long id) {
    return journalQueryService.find(id);
  }

  @QueryMapping
  public AccountBalance accountBalance(@Argument Long accountId) {
    return ledgerQueryService.balance(accountId);
  }

  @SchemaMapping(typeName = "Journal", field = "entries")
  public List<JournalEntry> entries(Journal journal) {
    return journalQueryService.entries(journal.getId());
  }

  @MutationMapping
  public ManualJournalResult postManualJournal(
      @Argument("input") PostManualJournalCommandData data) {
    return postManualJournalCommand.execute(data);
  }
}
