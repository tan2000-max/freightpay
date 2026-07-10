package com.freightpay.identity.domain.service;

import com.freightpay.common.command.CommandExecutor;
import com.freightpay.common.multitenant.TenantContext;
import com.freightpay.identity.domain.command.LoginCommand;
import com.freightpay.identity.domain.command.LoginCommand.LoginCommandData;
import com.freightpay.identity.domain.command.LogoutCommand;
import com.freightpay.identity.domain.command.RefreshSessionCommand;
import com.freightpay.identity.domain.command.SelectTenantCommand;
import com.freightpay.identity.domain.command.SelectTenantCommand.ResolvedTenantSelection;
import com.freightpay.identity.domain.command.SelectTenantCommand.SelectTenantCommandData;
import com.freightpay.identity.domain.dto.LoginResult;
import com.freightpay.identity.domain.dto.SessionTokens;
import com.freightpay.identity.domain.entity.Tenant;
import com.freightpay.identity.domain.exception.RevokedSessionException;
import com.freightpay.identity.domain.repository.TenantRepository;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class AuthService {

  private final CommandExecutor commandExecutor;
  private final LoginCommand loginCommand;
  private final SelectTenantCommand selectTenantCommand;
  private final RefreshSessionCommand refreshSessionCommand;
  private final LogoutCommand logoutCommand;
  private final RefreshTokenService refreshTokenService;
  private final TenantRepository tenantRepository;

  public LoginResult login(LoginCommandData data) {
    return commandExecutor.executeAsRoot(() -> loginCommand.execute(data));
  }

  public SessionTokens selectTenant(SelectTenantCommandData data) {
    ResolvedTenantSelection selection =
        commandExecutor.executeAsRoot(() -> selectTenantCommand.execute(data));
    TenantContext tenantContext =
        TenantContext.builder()
            .tenantId(selection.getTenantId())
            .userId(selection.getUserId())
            .membershipId(selection.getMembershipId())
            .roles(Set.of(selection.getRole()))
            .build();
    return commandExecutor.executeWithinTenant(
        tenantContext, () -> refreshSessionCommand.start(selection));
  }

  public SessionTokens refresh(String rawRefreshToken) {
    Tenant tenant = resolveRefreshTenant(rawRefreshToken);
    return commandExecutor.executeWithinTenant(
        TenantContext.builder().tenantId(tenant.getId()).build(),
        () -> refreshSessionCommand.refresh(rawRefreshToken));
  }

  public void logout(String rawRefreshToken) {
    Tenant tenant = resolveRefreshTenant(rawRefreshToken);
    commandExecutor.executeWithinTenant(
        TenantContext.builder().tenantId(tenant.getId()).build(),
        () -> {
          logoutCommand.execute(rawRefreshToken);
          return null;
        });
  }

  private Tenant resolveRefreshTenant(String rawRefreshToken) {
    final String tenantPublicKey;
    try {
      tenantPublicKey = refreshTokenService.tenantPublicKey(rawRefreshToken);
    } catch (IllegalArgumentException exception) {
      throw new RevokedSessionException();
    }
    return commandExecutor.executeAsRoot(
        () ->
            tenantRepository
                .findByPublicKeyAndActiveTrue(tenantPublicKey)
                .orElseThrow(RevokedSessionException::new));
  }
}
