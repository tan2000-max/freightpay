package com.freightpay.identity.domain.command;

import com.freightpay.audit.domain.command.RecordAuditEventCommand;
import com.freightpay.audit.domain.command.RecordAuditEventCommand.RecordAuditEventCommandData;
import com.freightpay.identity.domain.entity.RefreshSession;
import com.freightpay.identity.domain.repository.RefreshSessionRepository;
import com.freightpay.identity.domain.service.RefreshTokenService;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class LogoutCommand {

  private final RefreshSessionRepository refreshSessionRepository;
  private final RefreshTokenService refreshTokenService;
  private final RecordAuditEventCommand recordAuditEventCommand;
  private final Clock clock;

  @Transactional
  public void execute(String rawRefreshToken) {
    RefreshSession session =
        refreshSessionRepository
            .findByTokenHash(refreshTokenService.hash(rawRefreshToken))
            .orElse(null);
    if (session == null) {
      return;
    }

    Instant now = clock.instant();
    var activeFamily =
        refreshSessionRepository.findAllByFamilyIdAndRevokedAtIsNull(session.getFamilyId());
    activeFamily.forEach(value -> value.setRevokedAt(now));
    refreshSessionRepository.saveAll(activeFamily);
    recordAuditEventCommand.execute(
        RecordAuditEventCommandData.builder()
            .action("TENANT_SESSION_LOGGED_OUT")
            .targetType("RefreshSession")
            .targetId(session.getId())
            .metadata(Map.of())
            .build());
  }
}
