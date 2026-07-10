package com.freightpay.identity.domain.command;

import com.freightpay.audit.domain.command.RecordAuditEventCommand;
import com.freightpay.audit.domain.command.RecordAuditEventCommand.RecordAuditEventCommandData;
import com.freightpay.common.idgen.IdGenerator;
import com.freightpay.common.multitenant.TenantContextThreadLocal;
import com.freightpay.identity.domain.command.SelectTenantCommand.ResolvedTenantSelection;
import com.freightpay.identity.domain.dto.SessionTokens;
import com.freightpay.identity.domain.entity.RefreshSession;
import com.freightpay.identity.domain.entity.Tenant;
import com.freightpay.identity.domain.entity.TenantMembership;
import com.freightpay.identity.domain.exception.RefreshTokenReuseException;
import com.freightpay.identity.domain.exception.RevokedSessionException;
import com.freightpay.identity.domain.repository.AppUserRepository;
import com.freightpay.identity.domain.repository.RefreshSessionRepository;
import com.freightpay.identity.domain.repository.TenantMembershipRepository;
import com.freightpay.identity.domain.repository.TenantRepository;
import com.freightpay.identity.domain.service.RefreshTokenService;
import com.freightpay.identity.domain.service.RefreshTokenService.TokenMaterial;
import com.freightpay.identity.infra.security.JwtService;
import com.freightpay.identity.infra.security.JwtService.IssuedAccessToken;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class RefreshSessionCommand {

  private static final Duration IDLE_LIFETIME = Duration.ofDays(7);
  private static final Duration ABSOLUTE_LIFETIME = Duration.ofDays(30);

  private final RefreshSessionRepository refreshSessionRepository;
  private final IdGenerator<Long> idGenerator;
  private final AppUserRepository appUserRepository;
  private final TenantMembershipRepository tenantMembershipRepository;
  private final TenantRepository tenantRepository;
  private final RefreshTokenService refreshTokenService;
  private final JwtService jwtService;
  private final RecordAuditEventCommand recordAuditEventCommand;
  private final Clock clock;

  @Transactional
  public SessionTokens start(ResolvedTenantSelection selection) {
    requireCurrentTenant(selection.getTenantId());
    Instant now = clock.instant();
    TokenMaterial token = refreshTokenService.issue(selection.getTenantPublicKey());
    RefreshSession session = new RefreshSession();
    session.setId(idGenerator.newId());
    session.setMembershipId(selection.getMembershipId());
    session.setFamilyId(idGenerator.newId());
    session.setTokenHash(token.getTokenHash());
    session.setIssuedAt(now);
    session.setLastUsedAt(now);
    session.setIdleExpiresAt(now.plus(IDLE_LIFETIME));
    session.setAbsoluteExpiresAt(now.plus(ABSOLUTE_LIFETIME));
    refreshSessionRepository.save(session);

    recordAuditEventCommand.execute(
        RecordAuditEventCommandData.builder()
            .action("TENANT_SESSION_CREATED")
            .targetType("RefreshSession")
            .targetId(session.getId())
            .metadata(Map.of("role", selection.getRole()))
            .build());
    return sessionTokens(
        selection.getUserId(),
        selection.getMembershipId(),
        selection.getTenantId(),
        selection.getRole(),
        session.getId(),
        token);
  }

  @Transactional(noRollbackFor = {RefreshTokenReuseException.class, RevokedSessionException.class})
  public SessionTokens refresh(String rawRefreshToken) {
    Instant now = clock.instant();
    RefreshSession current =
        refreshSessionRepository
            .findByTokenHash(refreshTokenService.hash(rawRefreshToken))
            .orElseThrow(RevokedSessionException::new);

    if (current.getRevokedAt() != null || current.getReplacedById() != null) {
      if (current.getReplacedById() != null) {
        revokeFamily(current.getFamilyId(), now);
        recordAuditEventCommand.execute(
            RecordAuditEventCommandData.builder()
                .action("REFRESH_TOKEN_REUSE_DETECTED")
                .targetType("RefreshSession")
                .targetId(current.getFamilyId())
                .metadata(Map.of())
                .build());
        throw new RefreshTokenReuseException();
      }
      throw new RevokedSessionException();
    }

    if (!now.isBefore(current.getIdleExpiresAt())
        || !now.isBefore(current.getAbsoluteExpiresAt())) {
      current.setRevokedAt(now);
      refreshSessionRepository.save(current);
      throw new RevokedSessionException();
    }

    TenantMembership membership =
        tenantMembershipRepository
            .findByIdAndActiveTrue(current.getMembershipId())
            .filter(value -> value.getTenantId().equals(current.getTenantId()))
            .orElseGet(
                () -> {
                  current.setRevokedAt(now);
                  refreshSessionRepository.save(current);
                  throw new RevokedSessionException();
                });
    Tenant tenant =
        tenantRepository
            .findById(current.getTenantId())
            .filter(Tenant::isActive)
            .orElseGet(
                () -> {
                  current.setRevokedAt(now);
                  refreshSessionRepository.save(current);
                  throw new RevokedSessionException();
                });
    appUserRepository
        .findByIdAndActiveTrue(membership.getUserId())
        .orElseGet(
            () -> {
              current.setRevokedAt(now);
              refreshSessionRepository.save(current);
              throw new RevokedSessionException();
            });

    TokenMaterial replacementToken = refreshTokenService.issue(tenant.getPublicKey());
    RefreshSession replacement = new RefreshSession();
    replacement.setId(idGenerator.newId());
    replacement.setMembershipId(current.getMembershipId());
    replacement.setFamilyId(current.getFamilyId());
    replacement.setTokenHash(replacementToken.getTokenHash());
    replacement.setIssuedAt(now);
    replacement.setLastUsedAt(now);
    Instant renewedIdleExpiry = now.plus(IDLE_LIFETIME);
    replacement.setIdleExpiresAt(
        renewedIdleExpiry.isBefore(current.getAbsoluteExpiresAt())
            ? renewedIdleExpiry
            : current.getAbsoluteExpiresAt());
    replacement.setAbsoluteExpiresAt(current.getAbsoluteExpiresAt());
    refreshSessionRepository.saveAndFlush(replacement);

    current.setLastUsedAt(now);
    current.setRevokedAt(now);
    current.setReplacedById(replacement.getId());
    refreshSessionRepository.save(current);

    recordAuditEventCommand.execute(
        RecordAuditEventCommandData.builder()
            .action("TENANT_SESSION_REFRESHED")
            .targetType("RefreshSession")
            .targetId(replacement.getId())
            .metadata(Map.of("previousSessionId", current.getId().toString()))
            .build());
    return sessionTokens(
        membership.getUserId(),
        membership.getId(),
        membership.getTenantId(),
        membership.getRole().name(),
        replacement.getId(),
        replacementToken);
  }

  private SessionTokens sessionTokens(
      Long userId,
      Long membershipId,
      Long tenantId,
      String role,
      Long sessionId,
      TokenMaterial refreshToken) {
    IssuedAccessToken accessToken =
        jwtService.issueAccessToken(userId, membershipId, tenantId, role, sessionId);
    return SessionTokens.builder()
        .accessToken(accessToken.getValue())
        .accessTokenExpiresAt(accessToken.getExpiresAt())
        .refreshToken(refreshToken.getRawToken())
        .csrfToken(refreshToken.getCsrfToken())
        .build();
  }

  private void requireCurrentTenant(Long expectedTenantId) {
    Long currentTenantId = TenantContextThreadLocal.requireTenantContext().getTenantId();
    if (!expectedTenantId.equals(currentTenantId)) {
      throw new IllegalStateException("Resolved membership tenant does not match execution tenant");
    }
  }

  private void revokeFamily(Long familyId, Instant revokedAt) {
    var activeSessions = refreshSessionRepository.findAllByFamilyIdAndRevokedAtIsNull(familyId);
    activeSessions.forEach(session -> session.setRevokedAt(revokedAt));
    refreshSessionRepository.saveAll(activeSessions);
  }
}
