package com.freightpay.identity.domain.repository;

import com.freightpay.common.repository.FreightPayRepository;
import com.freightpay.identity.domain.entity.TenantMembership;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TenantMembershipRepository extends FreightPayRepository<TenantMembership, UUID> {

  List<TenantMembership> findAllByUserIdAndActiveTrue(UUID userId);

  Optional<TenantMembership> findByIdAndUserIdAndActiveTrue(UUID id, UUID userId);

  Optional<TenantMembership> findByIdAndActiveTrue(UUID id);
}
