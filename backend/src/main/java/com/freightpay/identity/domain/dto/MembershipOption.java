package com.freightpay.identity.domain.dto;

import lombok.Builder;
import lombok.Data;

@Builder
@Data
public class MembershipOption {
  private Long membershipId;
  private String tenantPublicKey;
  private String tenantName;
  private String role;
}
