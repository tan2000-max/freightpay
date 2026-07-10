package com.freightpay.identity.domain.repository;

import com.freightpay.identity.domain.entity.Tenant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TenantRepository extends JpaRepository<Tenant, UUID> {

  Optional<Tenant> findByPublicKeyAndActiveTrue(String publicKey);
}
