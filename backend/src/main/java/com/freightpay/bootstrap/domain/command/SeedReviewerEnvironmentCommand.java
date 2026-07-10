package com.freightpay.bootstrap.domain.command;

import com.freightpay.bootstrap.domain.command.SeedReviewerOrganizationCommand.ReviewerIdentityData;
import com.freightpay.bootstrap.domain.command.SeedReviewerOrganizationCommand.ReviewerVendorData;
import com.freightpay.bootstrap.domain.command.SeedReviewerOrganizationCommand.SeedReviewerOrganizationCommandData;
import com.freightpay.common.command.CommandExecutor;
import com.freightpay.common.idgen.IdGenerator;
import com.freightpay.common.money.Currency;
import com.freightpay.common.multitenant.TenantContext;
import com.freightpay.identity.domain.entity.Role;
import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class SeedReviewerEnvironmentCommand {

  private final IdGenerator<Long> idGenerator;
  private final CommandExecutor commandExecutor;
  private final SeedReviewerOrganizationCommand seedReviewerOrganizationCommand;

  public void execute(String password) {
    if (password == null || password.isBlank()) {
      throw new IllegalArgumentException("Reviewer bootstrap password is required");
    }
    seed(northstarDefinition(password));
    seed(mapleDefinition(password));
  }

  SeedReviewerOrganizationCommandData northstarDefinition(String password) {
    return SeedReviewerOrganizationCommandData.builder()
        .tenantId(idGenerator.newId())
        .publicKey("northstar-logistics")
        .name("Northstar Logistics")
        .timeZone("America/Chicago")
        .referencePrefix("NS")
        .usdCadRate(new BigDecimal("1.372500000000"))
        .password(password)
        .identities(
            List.of(
                identity("admin@northstar.test", "Maya Chen", Role.AP_ADMIN),
                identity("operator@northstar.test", "Jordan Bell", Role.AP_OPERATOR),
                identity("auditor@northstar.test", "Sofia Reyes", Role.AUDITOR)))
        .usdVendor(
            vendor("Atlas Linehaul Inc.", "ATL-0098", "remit@atlaslinehaul.com", Currency.USD, 14))
        .cadVendor(
            vendor(
                "Frontier Warehousing", "FRONT-22", "ap@frontierwarehousing.ca", Currency.CAD, 7))
        .draftVendor(
            vendor(
                "Great Lakes Express", "GLX-88", "payments@greatlakesexpress.ca", Currency.CAD, 30))
        .overdueInvoiceTotalMinor(4_825_000L)
        .paidInvoiceTotalMinor(925_000L)
        .cadInvoiceTotalMinor(8_964_200L)
        .draftInvoiceTotalMinor(1_245_000L)
        .build();
  }

  private SeedReviewerOrganizationCommandData mapleDefinition(String password) {
    return SeedReviewerOrganizationCommandData.builder()
        .tenantId(idGenerator.newId())
        .publicKey("maple-freight-systems")
        .name("Maple Freight Systems")
        .timeZone("America/Toronto")
        .referencePrefix("MAP")
        .usdCadRate(new BigDecimal("1.365000000000"))
        .password(password)
        .identities(
            List.of(
                identity("admin@maplefreight.test", "Olivia Martin", Role.AP_ADMIN),
                identity("operator@maplefreight.test", "Liam Patel", Role.AP_OPERATOR),
                identity("auditor@maplefreight.test", "Chloe Tremblay", Role.AUDITOR)))
        .usdVendor(
            vendor(
                "Cascadia Carriers Ltd.",
                "CAS-410",
                "remittance@cascadiacarriers.ca",
                Currency.USD,
                14))
        .cadVendor(
            vendor(
                "Laurentian Warehousing", "LAUR-27", "ap@laurentianwarehouse.ca", Currency.CAD, 10))
        .draftVendor(
            vendor(
                "Trans-Canada Express",
                "TCX-73",
                "payments@transcanadaexpress.ca",
                Currency.CAD,
                30))
        .overdueInvoiceTotalMinor(3_675_000L)
        .paidInvoiceTotalMinor(785_000L)
        .cadInvoiceTotalMinor(6_428_500L)
        .draftInvoiceTotalMinor(2_180_000L)
        .build();
  }

  private void seed(SeedReviewerOrganizationCommandData data) {
    ReviewerIdentityData admin =
        data.getIdentities().stream()
            .filter(identity -> identity.getRole() == Role.AP_ADMIN)
            .findFirst()
            .orElseThrow(
                () -> new IllegalStateException("Reviewer organization requires an admin"));
    TenantContext context =
        TenantContext.builder()
            .tenantId(data.getTenantId())
            .userId(admin.getUserId())
            .membershipId(admin.getMembershipId())
            .roles(Set.of(Role.AP_ADMIN.name()))
            .build();
    commandExecutor.executeWithinTenant(
        context,
        () -> {
          seedReviewerOrganizationCommand.execute(data);
          return null;
        });
  }

  private ReviewerIdentityData identity(String email, String displayName, Role role) {
    return ReviewerIdentityData.builder()
        .userId(idGenerator.newId())
        .membershipId(idGenerator.newId())
        .email(email)
        .displayName(displayName)
        .role(role)
        .build();
  }

  private ReviewerVendorData vendor(
      String name, String reference, String email, Currency currency, int terms) {
    return ReviewerVendorData.builder()
        .name(name)
        .externalReference(reference)
        .remittanceEmail(email)
        .currency(currency)
        .paymentTermsDays(terms)
        .build();
  }
}
