package com.freightpay.identity.domain.command;

import com.freightpay.identity.domain.dto.LoginResult;
import com.freightpay.identity.domain.dto.MembershipOption;
import com.freightpay.identity.domain.entity.AppUser;
import com.freightpay.identity.domain.entity.Tenant;
import com.freightpay.identity.domain.entity.TenantMembership;
import com.freightpay.identity.domain.exception.AuthenticationFailedException;
import com.freightpay.identity.domain.repository.AppUserRepository;
import com.freightpay.identity.domain.repository.TenantMembershipRepository;
import com.freightpay.identity.domain.repository.TenantRepository;
import com.freightpay.identity.infra.security.JwtService;
import jakarta.annotation.PostConstruct;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.Builder;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class LoginCommand {

  private final AppUserRepository appUserRepository;
  private final TenantMembershipRepository tenantMembershipRepository;
  private final TenantRepository tenantRepository;
  private final PasswordEncoder passwordEncoder;
  private final JwtService jwtService;

  private String dummyPasswordHash;

  @PostConstruct
  void initializeDummyPasswordHash() {
    dummyPasswordHash = passwordEncoder.encode(UUID.randomUUID().toString());
  }

  @Transactional(readOnly = true)
  public LoginResult execute(LoginCommandData data) {
    String normalizedEmail = normalizeEmail(data == null ? null : data.getEmail());
    String password = data == null ? null : data.getPassword();

    AppUser user =
        appUserRepository.findByEmailNormalizedAndActiveTrue(normalizedEmail).orElse(null);
    String candidateHash = user == null ? dummyPasswordHash : user.getPasswordHash();
    boolean passwordMatches = password != null && passwordEncoder.matches(password, candidateHash);
    if (user == null || !passwordMatches) {
      throw new AuthenticationFailedException();
    }

    List<TenantMembership> memberships =
        tenantMembershipRepository.findAllByUserIdAndActiveTrue(user.getId());
    Map<UUID, Tenant> activeTenants =
        tenantRepository
            .findAllById(memberships.stream().map(TenantMembership::getTenantId).toList())
            .stream()
            .filter(Tenant::isActive)
            .collect(Collectors.toMap(Tenant::getId, Function.identity()));

    List<MembershipOption> options =
        memberships.stream()
            .filter(membership -> activeTenants.containsKey(membership.getTenantId()))
            .map(
                membership -> {
                  Tenant tenant = activeTenants.get(membership.getTenantId());
                  return MembershipOption.builder()
                      .membershipId(membership.getId())
                      .tenantPublicKey(tenant.getPublicKey())
                      .tenantName(tenant.getName())
                      .role(membership.getRole().name())
                      .build();
                })
            .sorted(Comparator.comparing(MembershipOption::getTenantName))
            .toList();
    if (options.isEmpty()) {
      throw new AuthenticationFailedException();
    }

    return LoginResult.builder()
        .displayName(user.getDisplayName())
        .tenantSelectionToken(jwtService.issueTenantSelectionToken(user.getId()))
        .memberships(options)
        .build();
  }

  private String normalizeEmail(String email) {
    if (email == null || email.isBlank()) {
      return "";
    }
    return email.trim().toLowerCase(Locale.ROOT);
  }

  @Builder
  @Data
  public static class LoginCommandData {
    private String email;
    private String password;
  }
}
