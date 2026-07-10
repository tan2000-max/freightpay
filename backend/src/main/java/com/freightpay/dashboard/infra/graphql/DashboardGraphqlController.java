package com.freightpay.dashboard.infra.graphql;

import com.freightpay.dashboard.domain.dto.DashboardSummary;
import com.freightpay.dashboard.domain.query.DashboardQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

@Controller
@RequiredArgsConstructor
public class DashboardGraphqlController {

  private final DashboardQueryService dashboardQueryService;

  @QueryMapping
  public DashboardSummary dashboard() {
    return dashboardQueryService.summary();
  }
}
