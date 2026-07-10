package com.freightpay.identity.domain.dto;

import java.util.List;
import lombok.Builder;
import lombok.Data;

@Builder
@Data
public class LoginResult {
  private String displayName;
  private String tenantSelectionToken;
  private List<MembershipOption> memberships;
}
