package com.freightpay.ledger.domain.service;

import com.freightpay.account.domain.entity.Account;
import com.freightpay.account.domain.repository.AccountRepository;
import com.freightpay.account.domain.service.AccountService;
import com.freightpay.common.idgen.IdGenerator;
import com.freightpay.common.multitenant.TenantContext;
import com.freightpay.common.multitenant.TenantContextThreadLocal;
import com.freightpay.common.text.TextNormalizer;
import com.freightpay.identity.domain.entity.Tenant;
import com.freightpay.identity.domain.exception.ForbiddenException;
import com.freightpay.identity.domain.repository.TenantRepository;
import com.freightpay.ledger.domain.entity.EntrySide;
import com.freightpay.ledger.domain.entity.Journal;
import com.freightpay.ledger.domain.entity.JournalEntry;
import com.freightpay.ledger.domain.exception.JournalConflictException;
import com.freightpay.ledger.domain.exception.UnbalancedJournalException;
import com.freightpay.ledger.domain.repository.JournalEntryRepository;
import com.freightpay.ledger.domain.repository.JournalRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class LedgerPostingService {

  private final JournalRepository journalRepository;
  private final IdGenerator<Long> idGenerator;
  private final JournalEntryRepository journalEntryRepository;
  private final AccountRepository accountRepository;
  private final AccountService accountService;
  private final TenantRepository tenantRepository;
  private final Clock clock;

  @Transactional
  public Journal post(PostingDraft draft) {
    return post(draft, false);
  }

  @Transactional
  public Journal postHistoricalReversal(PostingDraft draft) {
    return post(draft, true);
  }

  private Journal post(PostingDraft draft, boolean historicalReversal) {
    TenantContext tenantContext = TenantContextThreadLocal.requireTenantContext();
    if (draft == null
        || draft.getJournalType() == null
        || draft.getEffectiveDate() == null
        || draft.getBaseCurrency() == null
        || draft.getLines() == null
        || draft.getLines().size() < 2) {
      throw new IllegalArgumentException(
          "A journal requires type, date, base currency, and two lines");
    }

    String businessReference = TextNormalizer.key(draft.getBusinessReference());
    if (businessReference == null || businessReference.length() > 160) {
      throw new IllegalArgumentException(
          "Business reference is required and limited to 160 characters");
    }
    if (journalRepository.existsByJournalTypeAndBusinessReference(
        draft.getJournalType(), businessReference)) {
      throw new JournalConflictException("Journal business reference already exists");
    }
    if ((draft.getClientReference() == null) != (draft.getPayloadFingerprint() == null)) {
      throw new IllegalArgumentException(
          "Client reference and payload fingerprint must be supplied together");
    }

    long baseDebits = 0;
    long baseCredits = 0;
    List<Account> accounts = new ArrayList<>(draft.getLines().size());
    for (PostingLine line : draft.getLines()) {
      if (line == null
          || line.getAccountId() == null
          || line.getSide() == null
          || line.getNativeCurrency() == null
          || line.getBaseCurrency() == null
          || line.getNativeAmountMinor() <= 0
          || line.getBaseAmountMinor() <= 0) {
        throw new IllegalArgumentException(
            "Every posting line requires positive native and base amounts");
      }
      if (line.getBaseCurrency() != draft.getBaseCurrency()) {
        throw new IllegalArgumentException("Posting line base currency does not match its journal");
      }
      if ((line.getRateVersionId() == null) != (line.getRateValue() == null)
          || (line.getRateValue() != null && line.getRateValue().signum() <= 0)) {
        throw new IllegalArgumentException(
            "Rate version and positive value must be supplied together");
      }
      Account account =
          historicalReversal
              ? accountService.requireExistingCurrency(
                  line.getAccountId(), line.getNativeCurrency())
              : accountService.requirePostable(line.getAccountId(), line.getNativeCurrency());
      accounts.add(account);
      if (line.getSide() == EntrySide.DEBIT) {
        baseDebits = Math.addExact(baseDebits, line.getBaseAmountMinor());
      } else {
        baseCredits = Math.addExact(baseCredits, line.getBaseAmountMinor());
      }
    }
    if (baseDebits != baseCredits) {
      throw new UnbalancedJournalException();
    }

    Instant now = Instant.now(clock);
    Journal journal = new Journal();
    journal.setId(idGenerator.newId());
    journal.setJournalType(draft.getJournalType());
    journal.setBusinessReference(businessReference);
    journal.setClientReference(TextNormalizer.key(draft.getClientReference()));
    journal.setPayloadFingerprint(draft.getPayloadFingerprint());
    journal.setEffectiveDate(draft.getEffectiveDate());
    journal.setDescription(TextNormalizer.display(draft.getDescription()));
    journal.setBaseCurrency(draft.getBaseCurrency());
    journal.setCorrelationId(idGenerator.newId());
    journal.setCreatedBy(tenantContext.getUserId());
    journal.setPostedAt(now);
    Journal saved = journalRepository.saveAndFlush(journal);

    List<JournalEntry> entries = new ArrayList<>(draft.getLines().size());
    for (int index = 0; index < draft.getLines().size(); index++) {
      PostingLine line = draft.getLines().get(index);
      JournalEntry entry = new JournalEntry();
      entry.setId(idGenerator.newId());
      entry.setJournalId(saved.getId());
      entry.setAccountId(line.getAccountId());
      entry.setSequence(index + 1);
      entry.setSide(line.getSide());
      entry.setNativeAmountMinor(line.getNativeAmountMinor());
      entry.setNativeCurrency(line.getNativeCurrency());
      entry.setBaseAmountMinor(line.getBaseAmountMinor());
      entry.setBaseCurrency(line.getBaseCurrency());
      entry.setRateVersionId(line.getRateVersionId());
      entry.setRateValue(line.getRateValue());
      entry.setCreatedAt(now);
      entries.add(entry);

      Account account = accounts.get(index);
      if (account.getFirstEntryAt() == null) {
        account.setFirstEntryAt(now);
        account.setUpdatedAt(now);
        accountRepository.save(account);
      }
    }
    journalEntryRepository.saveAllAndFlush(entries);

    Tenant tenant =
        tenantRepository
            .findById(tenantContext.getTenantId())
            .filter(Tenant::isActive)
            .orElseThrow(() -> new ForbiddenException("Tenant is not active"));
    if (tenant.getFirstPostedAt() == null) {
      tenant.setFirstPostedAt(now);
      tenant.setUpdatedAt(now);
      tenantRepository.save(tenant);
    }
    return saved;
  }
}
