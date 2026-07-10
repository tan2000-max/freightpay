package com.freightpay.bootstrap.domain.command;

import com.freightpay.account.domain.command.CreateAccountCommand;
import com.freightpay.account.domain.command.CreateAccountCommand.CreateAccountCommandData;
import com.freightpay.account.domain.entity.Account;
import com.freightpay.account.domain.entity.AccountPurpose;
import com.freightpay.account.domain.entity.AccountType;
import com.freightpay.common.idgen.IdGenerator;
import com.freightpay.common.money.Currency;
import com.freightpay.fx.domain.command.CreateExchangeRateCommand;
import com.freightpay.fx.domain.command.CreateExchangeRateCommand.CreateExchangeRateCommandData;
import com.freightpay.identity.domain.entity.AppUser;
import com.freightpay.identity.domain.entity.Role;
import com.freightpay.identity.domain.entity.Tenant;
import com.freightpay.identity.domain.entity.TenantMembership;
import com.freightpay.identity.domain.repository.AppUserRepository;
import com.freightpay.identity.domain.repository.TenantMembershipRepository;
import com.freightpay.identity.domain.repository.TenantRepository;
import com.freightpay.invoice.domain.command.CreateInvoiceDraftCommand;
import com.freightpay.invoice.domain.command.CreateInvoiceDraftCommand.CreateInvoiceDraftCommandData;
import com.freightpay.invoice.domain.command.CreateInvoiceDraftCommand.InvoiceLineData;
import com.freightpay.invoice.domain.command.SendInvoiceCommand;
import com.freightpay.invoice.domain.entity.Invoice;
import com.freightpay.payment.domain.command.ApplyPaymentCommand;
import com.freightpay.payment.domain.command.ApplyPaymentCommand.ApplyPaymentCommandData;
import com.freightpay.payment.domain.entity.Payment;
import com.freightpay.refund.domain.command.CreateRefundCommand;
import com.freightpay.refund.domain.command.CreateRefundCommand.CreateRefundCommandData;
import com.freightpay.vendor.domain.command.CreateVendorCommand;
import com.freightpay.vendor.domain.command.CreateVendorCommand.CreateVendorCommandData;
import com.freightpay.vendor.domain.entity.Vendor;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import lombok.Builder;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class SeedReviewerOrganizationCommand {

  private final TenantRepository tenantRepository;
  private final AppUserRepository appUserRepository;
  private final TenantMembershipRepository tenantMembershipRepository;
  private final PasswordEncoder passwordEncoder;
  private final IdGenerator<Long> idGenerator;
  private final CreateAccountCommand createAccountCommand;
  private final CreateVendorCommand createVendorCommand;
  private final CreateExchangeRateCommand createExchangeRateCommand;
  private final CreateInvoiceDraftCommand createInvoiceDraftCommand;
  private final SendInvoiceCommand sendInvoiceCommand;
  private final ApplyPaymentCommand applyPaymentCommand;
  private final CreateRefundCommand createRefundCommand;
  private final Clock clock;

  @Transactional
  public void execute(SeedReviewerOrganizationCommandData data) {
    if (tenantRepository.existsByPublicKey(data.getPublicKey())) {
      return;
    }

    Instant now = clock.instant();
    Tenant tenant = new Tenant();
    tenant.setId(data.getTenantId());
    tenant.setPublicKey(data.getPublicKey());
    tenant.setName(data.getName());
    tenant.setBaseCurrency(Currency.USD.name());
    tenant.setTimeZone(data.getTimeZone());
    tenant.setActive(true);
    tenant.setCreatedAt(now);
    tenant.setUpdatedAt(now);
    tenantRepository.save(tenant);

    for (ReviewerIdentityData identity : data.getIdentities()) {
      AppUser user = new AppUser();
      user.setId(identity.getUserId());
      user.setEmailNormalized(identity.getEmail().trim().toLowerCase(Locale.ROOT));
      user.setEmailDisplay(identity.getEmail().trim());
      user.setPasswordHash(passwordEncoder.encode(data.getPassword()));
      user.setDisplayName(identity.getDisplayName());
      user.setActive(true);
      user.setCreatedAt(now);
      user.setUpdatedAt(now);
      appUserRepository.save(user);

      TenantMembership membership = new TenantMembership();
      membership.setId(identity.getMembershipId());
      membership.setTenantId(data.getTenantId());
      membership.setUserId(identity.getUserId());
      membership.setRole(identity.getRole());
      membership.setActive(true);
      membership.setCreatedAt(now);
      membership.setUpdatedAt(now);
      tenantMembershipRepository.save(membership);
    }

    seedFinancialHistory(data, tenant);
  }

  private void seedFinancialHistory(SeedReviewerOrganizationCommandData data, Tenant tenant) {
    LocalDate today = LocalDate.now(clock.withZone(ZoneId.of(tenant.getTimeZone())));
    createExchangeRateCommand.execute(
        CreateExchangeRateCommandData.builder()
            .effectiveDate(today)
            .rate(data.getUsdCadRate())
            .build());

    Account cash =
        createAccount(
            "1000-CASH-USD",
            "Operating cash — USD",
            AccountType.ASSET,
            AccountPurpose.GENERAL,
            Currency.USD);
    createAccount(
        "2000-AP-USD",
        "Accounts payable — USD",
        AccountType.LIABILITY,
        AccountPurpose.ACCOUNTS_PAYABLE,
        Currency.USD);
    createAccount(
        "2010-AP-CAD",
        "Accounts payable — CAD",
        AccountType.LIABILITY,
        AccountPurpose.ACCOUNTS_PAYABLE,
        Currency.CAD);
    Account linehaulUsd =
        createAccount(
            "5100-LINEHAUL",
            "Linehaul expense",
            AccountType.EXPENSE,
            AccountPurpose.GENERAL,
            Currency.USD);
    Account fuelUsd =
        createAccount(
            "5120-FUEL",
            "Fuel surcharge expense",
            AccountType.EXPENSE,
            AccountPurpose.GENERAL,
            Currency.USD);
    Account linehaulCad =
        createAccount(
            "5110-LINEHAUL-CAD",
            "Linehaul expense — CAD",
            AccountType.EXPENSE,
            AccountPurpose.GENERAL,
            Currency.CAD);
    Account fuelCad =
        createAccount(
            "5130-FUEL-CAD",
            "Fuel surcharge expense — CAD",
            AccountType.EXPENSE,
            AccountPurpose.GENERAL,
            Currency.CAD);

    Vendor usdVendor = createVendor(data.getUsdVendor());
    Vendor cadVendor = createVendor(data.getCadVendor());
    Vendor draftVendor = createVendor(data.getDraftVendor());

    Invoice overdue =
        createInvoice(
            usdVendor,
            data.getReferencePrefix() + "-INV-OVERDUE",
            today.minusDays(10),
            today.minusDays(1),
            Currency.USD,
            Currency.USD,
            linehaulUsd,
            fuelUsd,
            data.getOverdueInvoiceTotalMinor());
    sendInvoiceCommand.execute(overdue.getId());
    long partialPaymentAmount = data.getOverdueInvoiceTotalMinor() / 4;
    Payment partialPayment =
        applyPaymentCommand
            .execute(
                ApplyPaymentCommandData.builder()
                    .provider("ACH Direct")
                    .providerPaymentId(data.getReferencePrefix() + "-PAY-PARTIAL")
                    .invoiceId(overdue.getId())
                    .sourceAccountId(cash.getId())
                    .amountMinor(partialPaymentAmount)
                    .currency(Currency.USD)
                    .occurredAt(clock.instant())
                    .build())
            .getPayment();
    createRefundCommand.execute(
        CreateRefundCommandData.builder()
            .paymentId(partialPayment.getId())
            .provider("ACH Direct")
            .providerRefundId(data.getReferencePrefix() + "-REFUND-PARTIAL")
            .amountMinor(partialPaymentAmount / 10)
            .reason("Carrier service credit")
            .build());

    Invoice paid =
        createInvoice(
            usdVendor,
            data.getReferencePrefix() + "-INV-PAID",
            today.minusDays(7),
            today.plusDays(7),
            Currency.USD,
            Currency.USD,
            linehaulUsd,
            fuelUsd,
            data.getPaidInvoiceTotalMinor());
    sendInvoiceCommand.execute(paid.getId());
    applyPaymentCommand.execute(
        ApplyPaymentCommandData.builder()
            .provider("ACH Direct")
            .providerPaymentId(data.getReferencePrefix() + "-PAY-PAID")
            .invoiceId(paid.getId())
            .sourceAccountId(cash.getId())
            .amountMinor(data.getPaidInvoiceTotalMinor())
            .currency(Currency.USD)
            .occurredAt(clock.instant())
            .build());

    Invoice cad =
        createInvoice(
            cadVendor,
            data.getReferencePrefix() + "-INV-CAD",
            today.minusDays(5),
            today.plusDays(5),
            Currency.CAD,
            Currency.USD,
            linehaulCad,
            fuelCad,
            data.getCadInvoiceTotalMinor());
    sendInvoiceCommand.execute(cad.getId());
    createInvoice(
        draftVendor,
        data.getReferencePrefix() + "-INV-DRAFT",
        today.minusDays(2),
        today.plusDays(28),
        Currency.CAD,
        Currency.CAD,
        linehaulCad,
        fuelCad,
        data.getDraftInvoiceTotalMinor());
  }

  private Account createAccount(
      String code, String name, AccountType type, AccountPurpose purpose, Currency currency) {
    return createAccountCommand
        .execute(
            CreateAccountCommandData.builder()
                .code(code)
                .name(name)
                .accountType(type)
                .purpose(purpose)
                .currency(currency)
                .build())
        .getValue();
  }

  private Vendor createVendor(ReviewerVendorData data) {
    return createVendorCommand
        .execute(
            CreateVendorCommandData.builder()
                .name(data.getName())
                .externalReference(data.getExternalReference())
                .remittanceEmail(data.getRemittanceEmail())
                .defaultCurrency(data.getCurrency())
                .defaultPaymentTermsDays(data.getPaymentTermsDays())
                .build())
        .getValue();
  }

  private Invoice createInvoice(
      Vendor vendor,
      String number,
      LocalDate invoiceDate,
      LocalDate dueDate,
      Currency invoiceCurrency,
      Currency settlementCurrency,
      Account linehaul,
      Account fuel,
      long total) {
    long fuelAmount = total / 8;
    return createInvoiceDraftCommand
        .execute(
            CreateInvoiceDraftCommandData.builder()
                .vendorId(vendor.getId())
                .invoiceNumber(number)
                .invoiceDate(invoiceDate)
                .dueDate(dueDate)
                .invoiceCurrency(invoiceCurrency)
                .settlementCurrency(settlementCurrency)
                .notes("Seeded freight operations example")
                .lines(
                    List.of(
                        InvoiceLineData.builder()
                            .description("Linehaul")
                            .quantity(BigDecimal.ONE)
                            .unitPriceMinor(total - fuelAmount)
                            .expenseAccountId(linehaul.getId())
                            .build(),
                        InvoiceLineData.builder()
                            .description("Fuel surcharge")
                            .quantity(BigDecimal.ONE)
                            .unitPriceMinor(fuelAmount)
                            .expenseAccountId(fuel.getId())
                            .build()))
                .build())
        .getValue();
  }

  @Data
  @Builder
  public static class SeedReviewerOrganizationCommandData {
    private Long tenantId;
    private String publicKey;
    private String name;
    private String timeZone;
    private String referencePrefix;
    private BigDecimal usdCadRate;
    private String password;
    private List<ReviewerIdentityData> identities;
    private ReviewerVendorData usdVendor;
    private ReviewerVendorData cadVendor;
    private ReviewerVendorData draftVendor;
    private long overdueInvoiceTotalMinor;
    private long paidInvoiceTotalMinor;
    private long cadInvoiceTotalMinor;
    private long draftInvoiceTotalMinor;
  }

  @Data
  @Builder
  public static class ReviewerIdentityData {
    private Long userId;
    private Long membershipId;
    private String email;
    private String displayName;
    private Role role;
  }

  @Data
  @Builder
  public static class ReviewerVendorData {
    private String name;
    private String externalReference;
    private String remittanceEmail;
    private Currency currency;
    private int paymentTermsDays;
  }
}
