package com.freightpay.common.command.impl;

import com.freightpay.common.command.Command;
import com.freightpay.common.command.CommandExecutor;
import com.freightpay.common.command.RootTenantExecutionCommand;
import com.freightpay.common.command.TenantAwareExecutionCommand;
import com.freightpay.common.multitenant.TenantContext;
import com.freightpay.common.multitenant.TenantIdentifierResolver;
import org.springframework.stereotype.Component;

@Component
public class CommandExecutorImpl implements CommandExecutor {

  private final TenantIdentifierResolver tenantIdentifierResolver;

  public CommandExecutorImpl(TenantIdentifierResolver tenantIdentifierResolver) {
    this.tenantIdentifierResolver = tenantIdentifierResolver;
  }

  @Override
  public <T> T executeWithinTenant(TenantContext tenantContext, Command<T> command) {
    return new TenantAwareExecutionCommand<>(tenantIdentifierResolver, tenantContext, command)
        .execute();
  }

  @Override
  public <T> T executeAsRoot(Command<T> command) {
    return new RootTenantExecutionCommand<>(tenantIdentifierResolver, command).execute();
  }
}
