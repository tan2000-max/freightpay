package com.freightpay.bootstrap.infra.local;

import com.freightpay.account.domain.command.CreateAccountCommand;
import com.freightpay.account.domain.command.CreateAccountCommand.CreateAccountCommandData;
import com.freightpay.account.domain.entity.Account;
import com.freightpay.account.domain.entity.AccountPurpose;
import com.freightpay.account.domain.entity.AccountType;
import com.freightpay.common.command.CommandExecutor;
import com.freightpay.common.idgen.IdGenerator;
import com.freightpay.common.money.Currency;
import com.freightpay.common.multitenant.TenantContext;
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
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
@Profile("local")
@ConditionalOnProperty(name = "freightpay.demo.seed-enabled", havingValue = "true")
@RequiredArgsConstructor
public class LocalDemoDataInitializer implements ApplicationRunner {

  private static final String DEMO_EMAIL = "admin@northstar.test";
  private static final String DEMO_PASSWORD = "FreightPay!2026";

  private final TenantRepository tenantRepository;
  private final AppUserRepository appUserRepository;
  private final TenantMembershipRepository tenantMembershipRepository;
  private final PasswordEncoder passwordEncoder;
  private final IdGenerator<Long> idGenerator;
  private final CommandExecutor commandExecutor;
  private final CreateAccountCommand createAccountCommand;
  private final CreateVendorCommand createVendorCommand;
  private final CreateExchangeRateCommand createExchangeRateCommand;
  private final CreateInvoiceDraftCommand createInvoiceDraftCommand;
  private final SendInvoiceCommand sendInvoiceCommand;
  private final ApplyPaymentCommand applyPaymentCommand;
  private final CreateRefundCommand createRefundCommand;
  private final Clock clock;

  @Override
  public void run(ApplicationArguments arguments) {
    if (appUserRepository.findByEmailNormalizedAndActiveTrue(DEMO_EMAIL).isPresent()) {
      return;
    }

    Instant now = clock.instant();
    Tenant tenant = new Tenant();
    tenant.setId(idGenerator.newId());
    tenant.setPublicKey("northstar-logistics");
    tenant.setName("Northstar Logistics");
    tenant.setBaseCurrency(Currency.USD.name());
    tenant.setTimeZone("America/Chicago");
    tenant.setActive(true);
    tenant.setCreatedAt(now);
    tenant.setUpdatedAt(now);
    tenantRepository.save(tenant);

    AppUser user = new AppUser();
    user.setId(idGenerator.newId());
    user.setEmailNormalized(DEMO_EMAIL);
    user.setEmailDisplay(DEMO_EMAIL);
    user.setPasswordHash(passwordEncoder.encode(DEMO_PASSWORD));
    user.setDisplayName("Maya Chen");
    user.setActive(true);
    user.setCreatedAt(now);
    user.setUpdatedAt(now);
    appUserRepository.save(user);

    Long membershipId = idGenerator.newId();
    TenantContext admin =
        TenantContext.builder()
            .tenantId(tenant.getId())
            .userId(user.getId())
            .membershipId(membershipId)
            .roles(Set.of(Role.AP_ADMIN.name()))
            .build();
    commandExecutor.executeWithinTenant(
        admin,
        () -> {
          TenantMembership membership = new TenantMembership();
          membership.setId(membershipId);
          membership.setTenantId(tenant.getId());
          membership.setUserId(user.getId());
          membership.setRole(Role.AP_ADMIN);
          membership.setActive(true);
          membership.setCreatedAt(now);
          membership.setUpdatedAt(now);
          tenantMembershipRepository.save(membership);
          seedTenant(tenant);
          return null;
        });
  }

  private void seedTenant(Tenant tenant) {
    LocalDate today = LocalDate.now(clock.withZone(ZoneId.of(tenant.getTimeZone())));
    createExchangeRateCommand.execute(
        CreateExchangeRateCommandData.builder()
            .effectiveDate(today)
            .rate(new BigDecimal("1.372500000000"))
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
    Account linehaul =
        createAccount(
            "5100-LINEHAUL",
            "Linehaul expense",
            AccountType.EXPENSE,
            AccountPurpose.GENERAL,
            Currency.USD);
    Account fuel =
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

    Vendor atlas =
        createVendor(
            "Atlas Linehaul Inc.", "ATL-0098", "remit@atlaslinehaul.com", Currency.USD, 14);
    Vendor frontier =
        createVendor(
            "Frontier Warehousing", "FRONT-22", "ap@frontierwarehousing.ca", Currency.CAD, 7);
    Vendor greatLakes =
        createVendor(
            "Great Lakes Express", "GLX-88", "payments@greatlakesexpress.ca", Currency.CAD, 30);

    Invoice overdue =
        createInvoice(
            atlas,
            "INV-2026-1048",
            today.minusDays(10),
            today.minusDays(1),
            Currency.USD,
            Currency.USD,
            linehaul,
            fuel,
            4_825_000L);
    sendInvoiceCommand.execute(overdue.getId());
    Payment payment =
        applyPaymentCommand
            .execute(
                ApplyPaymentCommandData.builder()
                    .provider("ACH Direct")
                    .providerPaymentId("pay-ATL-94812")
                    .invoiceId(overdue.getId())
                    .sourceAccountId(cash.getId())
                    .amountMinor(1_200_000L)
                    .currency(Currency.USD)
                    .occurredAt(clock.instant())
                    .build())
            .getPayment();
    createRefundCommand.execute(
        CreateRefundCommandData.builder()
            .paymentId(payment.getId())
            .provider("ACH Direct")
            .providerRefundId("refund-ATL-120")
            .amountMinor(125_000L)
            .reason("Carrier service credit")
            .build());

    Invoice cad =
        createInvoice(
            frontier,
            "FW-78421",
            today.minusDays(5),
            today.plusDays(5),
            Currency.CAD,
            Currency.USD,
            linehaulCad,
            fuelCad,
            8_964_200L);
    sendInvoiceCommand.execute(cad.getId());
    createInvoice(
        greatLakes,
        "GLX-8807",
        today.minusDays(2),
        today.plusDays(28),
        Currency.CAD,
        Currency.CAD,
        linehaulCad,
        fuelCad,
        1_245_000L);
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

  private Vendor createVendor(
      String name, String reference, String email, Currency currency, int terms) {
    return createVendorCommand
        .execute(
            CreateVendorCommandData.builder()
                .name(name)
                .externalReference(reference)
                .remittanceEmail(email)
                .defaultCurrency(currency)
                .defaultPaymentTermsDays(terms)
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
}
