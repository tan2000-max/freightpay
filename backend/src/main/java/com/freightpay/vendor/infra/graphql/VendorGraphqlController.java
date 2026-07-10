package com.freightpay.vendor.infra.graphql;

import com.freightpay.common.dto.MutationResult;
import com.freightpay.common.pagination.CursorConnection;
import com.freightpay.vendor.domain.command.ArchiveVendorCommand;
import com.freightpay.vendor.domain.command.CreateVendorCommand;
import com.freightpay.vendor.domain.command.CreateVendorCommand.CreateVendorCommandData;
import com.freightpay.vendor.domain.command.UpdateVendorCommand;
import com.freightpay.vendor.domain.command.UpdateVendorCommand.UpdateVendorCommandData;
import com.freightpay.vendor.domain.entity.Vendor;
import com.freightpay.vendor.domain.query.VendorQueryService;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

@Controller
@RequiredArgsConstructor
public class VendorGraphqlController {

  private final VendorQueryService vendorQueryService;
  private final CreateVendorCommand createVendorCommand;
  private final UpdateVendorCommand updateVendorCommand;
  private final ArchiveVendorCommand archiveVendorCommand;

  @QueryMapping
  public CursorConnection<Vendor> vendors(
      @Argument Integer first, @Argument String after, @Argument Boolean active) {
    return vendorQueryService.list(first, after, active);
  }

  @QueryMapping
  public Vendor vendor(@Argument UUID id) {
    return vendorQueryService.find(id);
  }

  @MutationMapping
  public VendorPayload createVendor(@Argument("input") CreateVendorCommandData data) {
    MutationResult<Vendor> result = createVendorCommand.execute(data);
    return new VendorPayload(result.getValue(), result.getCorrelationId());
  }

  @MutationMapping
  public VendorPayload updateVendor(@Argument("input") UpdateVendorCommandData data) {
    MutationResult<Vendor> result = updateVendorCommand.execute(data);
    return new VendorPayload(result.getValue(), result.getCorrelationId());
  }

  @MutationMapping
  public VendorPayload archiveVendor(@Argument UUID id) {
    MutationResult<Vendor> result = archiveVendorCommand.execute(id);
    return new VendorPayload(result.getValue(), result.getCorrelationId());
  }

  @Value
  public static class VendorPayload {
    Vendor vendor;
    UUID correlationId;
  }
}
