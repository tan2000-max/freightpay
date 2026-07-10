package com.freightpay.ledger.domain.command;

import com.freightpay.audit.domain.command.RecordAuditEventCommand;
import com.freightpay.audit.domain.command.RecordAuditEventCommand.RecordAuditEventCommandData;
import com.freightpay.common.money.Currency;
import com.freightpay.common.multitenant.TenantContext;
import com.freightpay.common.multitenant.TenantContextThreadLocal;
import com.freightpay.common.security.Sha256;
import com.freightpay.common.text.TextNormalizer;
import com.freightpay.common.validation.CommandValidator;
import com.freightpay.fx.domain.service.ExchangeRateSnapshot;
import com.freightpay.fx.domain.service.FxService;
import com.freightpay.identity.domain.entity.Tenant;
import com.freightpay.identity.domain.exception.ForbiddenException;
import com.freightpay.identity.domain.repository.TenantRepository;
import com.freightpay.ledger.domain.dto.ManualJournalResult;
import com.freightpay.ledger.domain.entity.EntrySide;
import com.freightpay.ledger.domain.entity.Journal;
import com.freightpay.ledger.domain.entity.JournalType;
import com.freightpay.ledger.domain.exception.IdempotencyConflictException;
import com.freightpay.ledger.domain.repository.JournalRepository;
import com.freightpay.ledger.domain.service.LedgerPostingService;
import com.freightpay.ledger.domain.service.PostingDraft;
import com.freightpay.ledger.domain.service.PostingLine;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import lombok.Builder;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class PostManualJournalCommand {

  private final JournalRepository journalRepository;
  private final LedgerPostingService ledgerPostingService;
  private final FxService fxService;
  private final TenantRepository tenantRepository;
  private final RecordAuditEventCommand recordAuditEventCommand;
  private final CommandValidator commandValidator;
  private final Clock clock;

  @Transactional
  public ManualJournalResult execute(PostManualJournalCommandData data) {
    TenantContext tenantContext = TenantContextThreadLocal.requireTenantContext();
    if (!tenantContext.getRoles().contains("AP_ADMIN")) {
      throw new ForbiddenException("Only AP Admin may post manual journals");
    }
    commandValidator.validate(data);
    if (data.getDebitAccountId().equals(data.getCreditAccountId())) {
      throw new IllegalArgumentException("Debit and credit accounts must be distinct");
    }

    Tenant tenant =
        tenantRepository
            .findById(tenantContext.getTenantId())
            .filter(Tenant::isActive)
            .orElseThrow(() -> new ForbiddenException("Tenant is not active"));
    LocalDate tenantToday = LocalDate.now(clock.withZone(ZoneId.of(tenant.getTimeZone())));
    if (data.getEffectiveDate().isAfter(tenantToday)) {
      throw new IllegalArgumentException("Manual journal date cannot be in the future");
    }

    String clientReference = TextNormalizer.key(data.getClientReference());
    String description = TextNormalizer.display(data.getDescription());
    String fingerprint =
        Sha256.hex(
            String.join(
                "\n",
                clientReference,
                data.getDebitAccountId().toString(),
                data.getCreditAccountId().toString(),
                Long.toString(data.getAmountMinor()),
                data.getCurrency().name(),
                data.getEffectiveDate().toString(),
                description == null ? "" : description));

    Journal existing = journalRepository.findByClientReference(clientReference).orElse(null);
    if (existing != null) {
      if (!fingerprint.equals(existing.getPayloadFingerprint())) {
        throw new IdempotencyConflictException();
      }
      recordAuditEventCommand.execute(
          RecordAuditEventCommandData.builder()
              .action("MANUAL_JOURNAL_REPLAYED")
              .targetType("Journal")
              .targetId(existing.getId())
              .correlationId(existing.getCorrelationId())
              .metadata(Map.of("clientReference", clientReference))
              .build());
      return new ManualJournalResult(existing, existing.getCorrelationId(), true);
    }

    Currency baseCurrency = Currency.valueOf(tenant.getBaseCurrency());
    long baseAmount = data.getAmountMinor();
    ExchangeRateSnapshot rate = null;
    if (data.getCurrency() != baseCurrency) {
      rate = fxService.snapshotFor(data.getEffectiveDate());
      baseAmount =
          fxService.convertRequiredPositive(
              data.getAmountMinor(), data.getCurrency(), baseCurrency, rate);
    }

    PostingLine debit =
        PostingLine.builder()
            .accountId(data.getDebitAccountId())
            .side(EntrySide.DEBIT)
            .nativeAmountMinor(data.getAmountMinor())
            .nativeCurrency(data.getCurrency())
            .baseAmountMinor(baseAmount)
            .baseCurrency(baseCurrency)
            .rateVersionId(rate == null ? null : rate.getRateId())
            .rateValue(rate == null ? null : rate.getRate())
            .build();
    PostingLine credit =
        PostingLine.builder()
            .accountId(data.getCreditAccountId())
            .side(EntrySide.CREDIT)
            .nativeAmountMinor(data.getAmountMinor())
            .nativeCurrency(data.getCurrency())
            .baseAmountMinor(baseAmount)
            .baseCurrency(baseCurrency)
            .rateVersionId(rate == null ? null : rate.getRateId())
            .rateValue(rate == null ? null : rate.getRate())
            .build();
    Journal journal =
        ledgerPostingService.post(
            PostingDraft.builder()
                .journalType(JournalType.MANUAL)
                .businessReference(clientReference)
                .clientReference(clientReference)
                .payloadFingerprint(fingerprint)
                .effectiveDate(data.getEffectiveDate())
                .description(description)
                .baseCurrency(baseCurrency)
                .line(debit)
                .line(credit)
                .build());

    recordAuditEventCommand.execute(
        RecordAuditEventCommandData.builder()
            .action("MANUAL_JOURNAL_POSTED")
            .targetType("Journal")
            .targetId(journal.getId())
            .correlationId(journal.getCorrelationId())
            .metadata(
                Map.of(
                    "clientReference", clientReference,
                    "amountMinor", data.getAmountMinor(),
                    "currency", data.getCurrency().name()))
            .build());
    return new ManualJournalResult(journal, journal.getCorrelationId(), false);
  }

  @Builder
  @Data
  public static class PostManualJournalCommandData {
    @NotBlank
    @Size(max = 160)
    private String clientReference;

    @NotNull private Long debitAccountId;
    @NotNull private Long creditAccountId;
    @Positive private long amountMinor;
    @NotNull private Currency currency;
    @NotNull private LocalDate effectiveDate;

    @Size(max = 500)
    private String description;
  }
}
