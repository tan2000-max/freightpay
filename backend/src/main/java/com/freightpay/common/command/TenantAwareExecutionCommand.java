package com.freightpay.common.command;

import com.freightpay.common.multitenant.TenantContext;
import com.freightpay.common.multitenant.TenantContextThreadLocal;
import com.freightpay.common.multitenant.TenantIdentifierResolver;

/** Installs the same tenant in both application and Hibernate contexts for one command. */
public class TenantAwareExecutionCommand<T> implements Command<T> {

  private final TenantIdentifierResolver tenantIdentifierResolver;
  private final TenantContext tenantContext;
  private final Command<T> command;

  public TenantAwareExecutionCommand(
      TenantIdentifierResolver tenantIdentifierResolver,
      TenantContext tenantContext,
      Command<T> command) {
    this.tenantIdentifierResolver = tenantIdentifierResolver;
    this.tenantContext = tenantContext;
    this.command = command;
  }

  @Override
  public T execute() {
    if (tenantContext == null || tenantContext.getTenantId() == null) {
      throw new IllegalArgumentException("Tenant identifier is required");
    }

    if (TenantContextThreadLocal.getTenantContext() != null
        || !TenantIdentifierResolver.UNSCOPED_TENANT_ID.equals(
            tenantIdentifierResolver.resolveCurrentTenantIdentifier())) {
      throw new IllegalStateException("Tenant context is already installed");
    }

    try {
      TenantContextThreadLocal.setTenantContext(tenantContext);
      tenantIdentifierResolver.setTenantId(tenantContext.getTenantId());
      return command.execute();
    } finally {
      TenantContextThreadLocal.clear();
      tenantIdentifierResolver.clear();
    }
  }
}
