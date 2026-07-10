package com.freightpay.common.multitenant;

import java.util.Set;
import java.util.UUID;
import lombok.Builder;
import lombok.Data;

/** Identity and authorization data for the tenant-scoped command currently executing. */
@Builder
@Data
public class TenantContext {

  private UUID tenantId;
  private UUID userId;
  private UUID membershipId;
  private UUID sessionId;

  @Builder.Default private Set<String> roles = Set.of();

  public boolean isSystemUser() {
    return userId == null;
  }
}
