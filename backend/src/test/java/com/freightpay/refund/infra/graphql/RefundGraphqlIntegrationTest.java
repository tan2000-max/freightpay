package com.freightpay.refund.infra.graphql;

import com.freightpay.refund.RefundIntegrationTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.graphql.ExecutionGraphQlService;
import org.springframework.graphql.test.tester.ExecutionGraphQlServiceTester;
import org.springframework.graphql.test.tester.GraphQlTester;

class RefundGraphqlIntegrationTest extends RefundIntegrationTestSupport {

  @Autowired private ExecutionGraphQlService executionGraphQlService;

  private GraphQlTester graphQlTester;

  @BeforeEach
  void setUpGraphql() {
    graphQlTester = ExecutionGraphQlServiceTester.create(executionGraphQlService);
  }

  @Test
  void createsAndListsOriginalRateRefundThroughGraphql() {
    execute(
            """
            mutation($paymentId: ID!) {
              createRefund(input: {
                paymentId: $paymentId,
                provider: "FREIGHTPAY_DEMO",
                providerRefundId: "ref-gql-1",
                amountMinor: 3333,
                reason: "Carrier reimbursement"
              }) {
                refund {
                  id outcome paymentAmountMinor invoiceAmountMinor baseAmountMinor rateValue
                }
                invoiceOutstandingMinor
                replayed
                correlationId
              }
            }
            """,
            "paymentId",
            originalPayment.getId().toString())
        .path("createRefund.refund.outcome")
        .entity(String.class)
        .isEqualTo("APPLIED")
        .path("createRefund.refund.invoiceAmountMinor")
        .entity(Long.class)
        .isEqualTo(4_500L)
        .path("createRefund.invoiceOutstandingMinor")
        .entity(Long.class)
        .isEqualTo(4_500L);

    execute(
            """
            query($paymentId: ID!) {
              refunds(first: 10, paymentId: $paymentId) {
                edges { cursor node { providerRefundId outcome } }
                pageInfo { hasNextPage endCursor }
              }
            }
            """,
            "paymentId",
            originalPayment.getId().toString())
        .path("refunds.edges")
        .entityList(Object.class)
        .hasSize(1);

    execute(
            """
            query($invoiceId: ID!) {
              refunds(first: 10, invoiceId: $invoiceId) {
                edges { node { providerRefundId invoiceAmountMinor } }
              }
            }
            """,
            "invoiceId",
            originalPayment.getInvoiceId().toString())
        .path("refunds.edges")
        .entityList(Object.class)
        .hasSize(1);
  }

  private GraphQlTester.Response execute(String document, String variable, Object value) {
    return commandExecutor.executeWithinTenant(
        admin(), () -> graphQlTester.document(document).variable(variable, value).execute());
  }
}
