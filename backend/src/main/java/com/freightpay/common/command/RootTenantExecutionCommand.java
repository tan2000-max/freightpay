package com.freightpay.common.command;

import com.freightpay.common.multitenant.TenantContext;
import com.freightpay.common.multitenant.TenantContextThreadLocal;
import com.freightpay.common.multitenant.TenantIdentifierResolver;

public class RootTenantExecutionCommand<T> implements Command<T> {

  private final TenantIdentifierResolver tenantIdentifierResolver;
  private final Command<T> command;

  public RootTenantExecutionCommand(
      TenantIdentifierResolver tenantIdentifierResolver, Command<T> command) {
    this.tenantIdentifierResolver = tenantIdentifierResolver;
    this.command = command;
  }

  @Override
  public T execute() {
    if (TenantContextThreadLocal.getTenantContext() != null
        || !TenantIdentifierResolver.UNSCOPED_TENANT_ID.equals(
            tenantIdentifierResolver.resolveCurrentTenantIdentifier())) {
      throw new IllegalStateException("Tenant context is already installed");
    }

    try {
      TenantContextThreadLocal.setTenantContext(
          TenantContext.builder().tenantId(TenantIdentifierResolver.ROOT_TENANT_ID).build());
      tenantIdentifierResolver.setTenantId(TenantIdentifierResolver.ROOT_TENANT_ID);
      return command.execute();
    } finally {
      TenantContextThreadLocal.clear();
      tenantIdentifierResolver.clear();
    }
  }
}
