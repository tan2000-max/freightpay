package com.freightpay.common.command;

import com.freightpay.common.multitenant.TenantContext;

public interface CommandExecutor {

  <T> T executeWithinTenant(TenantContext tenantContext, Command<T> command);

  <T> T executeAsRoot(Command<T> command);
}
