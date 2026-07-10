package com.freightpay.identity.domain.repository;

import com.freightpay.common.repository.FreightPayRepository;
import com.freightpay.identity.domain.entity.RefreshSession;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;

public interface RefreshSessionRepository extends FreightPayRepository<RefreshSession, Long> {

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  Optional<RefreshSession> findByTokenHash(String tokenHash);

  List<RefreshSession> findAllByFamilyIdAndRevokedAtIsNull(Long familyId);
}
