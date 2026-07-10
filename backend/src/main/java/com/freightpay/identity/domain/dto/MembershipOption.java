package com.freightpay.identity.domain.dto;

import lombok.Builder;
import lombok.Data;
import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

@Builder
@Data
public class MembershipOption {
  @JsonSerialize(using = ToStringSerializer.class)
  private Long membershipId;

  private String tenantPublicKey;
  private String tenantName;
  private String role;
}
