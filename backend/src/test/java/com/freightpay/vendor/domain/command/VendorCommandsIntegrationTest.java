package com.freightpay.vendor.domain.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.freightpay.common.command.CommandExecutor;
import com.freightpay.common.money.Currency;
import com.freightpay.common.multitenant.TenantContext;
import com.freightpay.identity.domain.exception.ForbiddenException;
import com.freightpay.support.PostgresIntegrationTest;
import com.freightpay.vendor.domain.command.CreateVendorCommand.CreateVendorCommandData;
import com.freightpay.vendor.domain.command.UpdateVendorCommand.UpdateVendorCommandData;
import com.freightpay.vendor.domain.entity.Vendor;
import com.freightpay.vendor.domain.exception.VendorConflictException;
import com.freightpay.vendor.domain.service.VendorService;
import com.freightpay.vendor.domain.service.VendorSnapshot;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

class VendorCommandsIntegrationTest extends PostgresIntegrationTest {

  private static final UUID TENANT_A = UUID.fromString("10000000-0000-0000-0000-000000000001");
  private static final UUID TENANT_B = UUID.fromString("20000000-0000-0000-0000-000000000002");

  @Autowired private ArchiveVendorCommand archiveVendorCommand;
  @Autowired private CommandExecutor commandExecutor;
  @Autowired private CreateVendorCommand createVendorCommand;
  @Autowired private JdbcClient jdbcClient;
  @Autowired private UpdateVendorCommand updateVendorCommand;
  @Autowired private VendorService vendorService;

  @BeforeEach
  void seedTenants() {
    insertTenant(TENANT_A, "northstar");
    insertTenant(TENANT_B, "mapleline");
  }

  @Test
  void normalizedExternalReferenceIsUniqueWithinOnlyItsTenant() {
    Vendor first = create(TENANT_A, admin(TENANT_A), "  carrier-7  ");
    Vendor otherTenant = create(TENANT_B, admin(TENANT_B), "CARRIER-7");

    assertThat(first.getExternalReference()).isEqualTo("carrier-7");
    assertThat(first.getExternalReferenceNormalized()).isEqualTo("CARRIER-7");
    assertThat(otherTenant.getExternalReferenceNormalized()).isEqualTo("CARRIER-7");
    assertThatThrownBy(() -> create(TENANT_A, operator(TENANT_A), "ＣＡＲＲＩＥＲ－７"))
        .isInstanceOf(VendorConflictException.class);
  }

  @Test
  void blankExternalReferencesRemainOptionalAndDoNotConflict() {
    assertThat(create(TENANT_A, operator(TENANT_A), " ").getExternalReferenceNormalized()).isNull();
    assertThat(create(TENANT_A, operator(TENANT_A), null).getExternalReferenceNormalized())
        .isNull();
  }

  @Test
  void operatorCanCreateAndEditButOnlyAdminCanArchive() {
    Vendor vendor = create(TENANT_A, operator(TENANT_A), "CARRIER-7");

    Vendor updated =
        commandExecutor
            .executeWithinTenant(
                operator(TENANT_A),
                () ->
                    updateVendorCommand.execute(
                        UpdateVendorCommandData.builder()
                            .vendorId(vendor.getId())
                            .name("Carrier Seven Logistics")
                            .externalReference("CARRIER-7")
                            .remittanceEmail("remit@carrier7.test")
                            .defaultCurrency(Currency.CAD)
                            .defaultPaymentTermsDays(45)
                            .build()))
            .getValue();

    assertThat(updated.getName()).isEqualTo("Carrier Seven Logistics");
    assertThat(updated.getDefaultCurrency()).isEqualTo(Currency.CAD);
    assertThatThrownBy(
            () ->
                commandExecutor.executeWithinTenant(
                    operator(TENANT_A), () -> archiveVendorCommand.execute(vendor.getId())))
        .isInstanceOf(ForbiddenException.class);

    Vendor archived =
        commandExecutor
            .executeWithinTenant(
                admin(TENANT_A), () -> archiveVendorCommand.execute(vendor.getId()))
            .getValue();
    assertThat(archived.isActive()).isFalse();
  }

  @Test
  void auditorCannotMutateAndInactiveVendorCannotBeSnapshottedForANewInvoice() {
    assertThatThrownBy(() -> create(TENANT_A, auditor(TENANT_A), "CARRIER-7"))
        .isInstanceOf(ForbiddenException.class);

    Vendor vendor = create(TENANT_A, admin(TENANT_A), "CARRIER-7");
    VendorSnapshot snapshot =
        commandExecutor.executeWithinTenant(
            admin(TENANT_A), () -> vendorService.snapshot(vendor.getId()));
    assertThat(snapshot.getName()).isEqualTo("Carrier Seven");
    assertThat(snapshot.getExternalReference()).isEqualTo("CARRIER-7");

    commandExecutor.executeWithinTenant(
        admin(TENANT_A), () -> archiveVendorCommand.execute(vendor.getId()));
    assertThatThrownBy(
            () ->
                commandExecutor.executeWithinTenant(
                    admin(TENANT_A), () -> vendorService.snapshot(vendor.getId())))
        .isInstanceOf(IllegalStateException.class);
  }

  private Vendor create(UUID tenantId, TenantContext actor, String externalReference) {
    return commandExecutor
        .executeWithinTenant(
            actor,
            () ->
                createVendorCommand.execute(
                    CreateVendorCommandData.builder()
                        .name("Carrier Seven")
                        .externalReference(externalReference)
                        .remittanceEmail("ap@carrier7.test")
                        .defaultCurrency(Currency.USD)
                        .defaultPaymentTermsDays(30)
                        .build()))
        .getValue();
  }

  private void insertTenant(UUID tenantId, String publicKey) {
    jdbcClient
        .sql(
            """
            insert into identity_schema.tenant
              (id, public_key, name, base_currency, time_zone, active, created_at, updated_at)
            values (:id, :publicKey, :name, 'USD', 'America/Chicago', true, now(), now())
            """)
        .param("id", tenantId)
        .param("publicKey", publicKey)
        .param("name", publicKey)
        .update();
  }

  private TenantContext admin(UUID tenantId) {
    return actor(tenantId, "AP_ADMIN");
  }

  private TenantContext operator(UUID tenantId) {
    return actor(tenantId, "AP_OPERATOR");
  }

  private TenantContext auditor(UUID tenantId) {
    return actor(tenantId, "AUDITOR");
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
