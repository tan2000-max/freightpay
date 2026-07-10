package com.freightpay.common.multitenant;

public final class TenantContextThreadLocal {

  private static final ThreadLocal<TenantContext> TENANT_CONTEXT = new ThreadLocal<>();

  private TenantContextThreadLocal() {}

  public static void setTenantContext(TenantContext tenantContext) {
    TENANT_CONTEXT.set(tenantContext);
  }

  public static TenantContext getTenantContext() {
    return TENANT_CONTEXT.get();
  }

  public static TenantContext requireTenantContext() {
    TenantContext tenantContext = getTenantContext();
    if (tenantContext == null) {
      throw new IllegalStateException("Tenant context is required");
    }
    return tenantContext;
  }

  public static void clear() {
    TENANT_CONTEXT.remove();
  }
}
