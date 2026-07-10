package com.freightpay.identity.domain.repository;

import com.freightpay.identity.domain.entity.AppUser;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AppUserRepository extends JpaRepository<AppUser, UUID> {

  Optional<AppUser> findByEmailNormalizedAndActiveTrue(String emailNormalized);

  Optional<AppUser> findByIdAndActiveTrue(UUID id);
}
