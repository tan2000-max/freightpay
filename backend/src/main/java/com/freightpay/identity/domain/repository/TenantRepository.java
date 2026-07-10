package com.freightpay.identity.domain.repository;

import com.freightpay.identity.domain.entity.Tenant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TenantRepository extends JpaRepository<Tenant, Long> {

  Optional<Tenant> findByPublicKeyAndActiveTrue(String publicKey);
}
