package com.freightpay.identity.domain.repository;

import com.freightpay.identity.domain.entity.AppUser;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AppUserRepository extends JpaRepository<AppUser, Long> {

  Optional<AppUser> findByEmailNormalizedAndActiveTrue(String emailNormalized);

  Optional<AppUser> findByIdAndActiveTrue(Long id);
}
