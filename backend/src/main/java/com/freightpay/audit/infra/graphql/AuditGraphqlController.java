package com.freightpay.audit.infra.graphql;

import com.freightpay.audit.domain.entity.AuditEvent;
import com.freightpay.audit.domain.query.AuditQueryService;
import com.freightpay.common.pagination.CursorConnection;
import lombok.RequiredArgsConstructor;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

@Controller
@RequiredArgsConstructor
public class AuditGraphqlController {

  private final AuditQueryService auditQueryService;

  @QueryMapping
  public CursorConnection<AuditEvent> auditEvents(@Argument Integer first, @Argument String after) {
    return auditQueryService.list(first, after);
  }
}
