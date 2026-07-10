package com.freightpay.common.multitenant;

import java.util.Set;
import lombok.Builder;
import lombok.Data;

/** Identity and authorization data for the tenant-scoped command currently executing. */
@Builder
@Data
public class TenantContext {

  private Long tenantId;
  private Long userId;
  private Long membershipId;
  private Long sessionId;

  @Builder.Default private Set<String> roles = Set.of();

  public boolean isSystemUser() {
    return userId == null;
  }
}
