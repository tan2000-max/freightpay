package com.freightpay.identity.domain.dto;

import java.util.UUID;
import lombok.Builder;
import lombok.Data;

@Builder
@Data
public class MembershipOption {
  private UUID membershipId;
  private String tenantPublicKey;
  private String tenantName;
  private String role;
}
