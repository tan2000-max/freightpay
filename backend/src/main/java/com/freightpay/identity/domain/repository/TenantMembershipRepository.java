package com.freightpay.identity.domain.repository;

import com.freightpay.common.repository.FreightPayRepository;
import com.freightpay.identity.domain.entity.TenantMembership;
import java.util.List;
import java.util.Optional;

public interface TenantMembershipRepository extends FreightPayRepository<TenantMembership, Long> {

  List<TenantMembership> findAllByUserIdAndActiveTrue(Long userId);

  Optional<TenantMembership> findByIdAndUserIdAndActiveTrue(Long id, Long userId);

  Optional<TenantMembership> findByIdAndActiveTrue(Long id);
}
