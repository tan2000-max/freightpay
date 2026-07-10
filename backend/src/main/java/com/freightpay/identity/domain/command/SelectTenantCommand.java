package com.freightpay.identity.domain.command;

import com.freightpay.identity.domain.entity.Tenant;
import com.freightpay.identity.domain.entity.TenantMembership;
import com.freightpay.identity.domain.exception.ForbiddenException;
import com.freightpay.identity.domain.repository.AppUserRepository;
import com.freightpay.identity.domain.repository.TenantMembershipRepository;
import com.freightpay.identity.domain.repository.TenantRepository;
import com.freightpay.identity.infra.security.JwtService;
import java.util.UUID;
import lombok.Builder;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class SelectTenantCommand {

  private final JwtService jwtService;
  private final AppUserRepository appUserRepository;
  private final TenantMembershipRepository tenantMembershipRepository;
  private final TenantRepository tenantRepository;

  @Transactional(readOnly = true)
  public ResolvedTenantSelection execute(SelectTenantCommandData data) {
    if (data == null || data.getMembershipId() == null) {
      throw new ForbiddenException("Membership is not available");
    }
    UUID userId = jwtService.verifyTenantSelectionToken(data.getTenantSelectionToken());
    appUserRepository
        .findByIdAndActiveTrue(userId)
        .orElseThrow(() -> new ForbiddenException("Membership is not available"));
    TenantMembership membership =
        tenantMembershipRepository
            .findByIdAndUserIdAndActiveTrue(data.getMembershipId(), userId)
            .orElseThrow(() -> new ForbiddenException("Membership is not available"));
    Tenant tenant =
        tenantRepository
            .findById(membership.getTenantId())
            .filter(Tenant::isActive)
            .orElseThrow(() -> new ForbiddenException("Membership is not available"));

    return ResolvedTenantSelection.builder()
        .userId(userId)
        .membershipId(membership.getId())
        .tenantId(tenant.getId())
        .tenantPublicKey(tenant.getPublicKey())
        .role(membership.getRole().name())
        .build();
  }

  @Builder
  @Data
  public static class SelectTenantCommandData {
    private String tenantSelectionToken;
    private UUID membershipId;
  }

  @Builder
  @Data
  public static class ResolvedTenantSelection {
    private UUID userId;
    private UUID membershipId;
    private UUID tenantId;
    private String tenantPublicKey;
    private String role;
  }
}
