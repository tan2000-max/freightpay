package com.freightpay.dashboard;

import static org.assertj.core.api.Assertions.assertThat;

import com.freightpay.dashboard.domain.dto.DashboardSummary;
import com.freightpay.dashboard.domain.query.DashboardQueryService;
import com.freightpay.refund.RefundIntegrationTestSupport;
import com.freightpay.refund.domain.command.CreateRefundCommand;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class DashboardIntegrationTest extends RefundIntegrationTestSupport {

  @Autowired private CreateRefundCommand createRefundCommand;
  @Autowired private DashboardQueryService dashboardQueryService;

  @Test
  void derivesOperationalMetricsFromImmutableHistory() {
    commandExecutor.executeWithinTenant(
        admin(), () -> createRefundCommand.execute(refund("ref-dashboard", 3_333)));

    DashboardSummary summary =
        commandExecutor.executeWithinTenant(admin(), dashboardQueryService::summary);

    assertThat(summary.getOpenInvoiceCount()).isEqualTo(1);
    assertThat(summary.getOverdueInvoiceCount()).isZero();
    assertThat(summary.getOutstandingBaseMinor()).isEqualTo(3_333);
    assertThat(summary.getAppliedPaymentCount()).isEqualTo(1);
    assertThat(summary.getAppliedRefundCount()).isEqualTo(1);
    assertThat(summary.getExposures())
        .anySatisfy(
            exposure -> {
              assertThat(exposure.getCurrency().name()).isEqualTo("CAD");
              assertThat(exposure.getOutstandingMinor()).isEqualTo(4_500);
            });
  }
}
