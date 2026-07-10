package com.freightpay.payment.infra.graphql;

import com.freightpay.payment.PaymentIntegrationTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.graphql.ExecutionGraphQlService;
import org.springframework.graphql.test.tester.ExecutionGraphQlServiceTester;
import org.springframework.graphql.test.tester.GraphQlTester;

class PaymentGraphqlIntegrationTest extends PaymentIntegrationTestSupport {

  @Autowired private ExecutionGraphQlService executionGraphQlService;

  private GraphQlTester graphQlTester;

  @BeforeEach
  void setUpGraphql() {
    graphQlTester = ExecutionGraphQlServiceTester.create(executionGraphQlService);
  }

  @Test
  void appliesAndListsAReplayablePaymentThroughGraphql() {
    execute(
            """
            mutation($invoiceId: ID!) {
              applyPayment(input: {
                provider: "FREIGHTPAY_DEMO",
                providerPaymentId: "pay-gql-1",
                invoiceId: $invoiceId,
                sourceAccountId: "5005",
                amountMinor: 4000,
                currency: USD,
                occurredAt: "2026-07-10T10:30:00Z"
              }) {
                payment { id outcome sourceAmountMinor appliedInvoiceAmountMinor rejectionCode }
                outstandingInvoiceMinor
                replayed
                correlationId
              }
            }
            """,
            "invoiceId",
            sentInvoice.getId().toString())
        .path("applyPayment.payment.outcome")
        .entity(String.class)
        .isEqualTo("APPLIED")
        .path("applyPayment.payment.appliedInvoiceAmountMinor")
        .entity(Long.class)
        .isEqualTo(5_400L)
        .path("applyPayment.outstandingInvoiceMinor")
        .entity(Long.class)
        .isEqualTo(8_100L);

    execute(
            """
            query($invoiceId: ID!) {
              payments(first: 10, invoiceId: $invoiceId) {
                edges { cursor node { providerPaymentId outcome } }
                pageInfo { hasNextPage endCursor }
              }
            }
            """,
            "invoiceId",
            sentInvoice.getId().toString())
        .path("payments.edges")
        .entityList(Object.class)
        .hasSize(1);
  }

  private GraphQlTester.Response execute(String document, String variable, Object value) {
    return commandExecutor.executeWithinTenant(
        operator(), () -> graphQlTester.document(document).variable(variable, value).execute());
  }
}
