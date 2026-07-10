package com.freightpay.common.multitenant;

import java.util.Map;
import java.util.UUID;
import org.hibernate.cfg.MultiTenancySettings;
import org.hibernate.context.spi.CurrentTenantIdentifierResolver;
import org.springframework.boot.hibernate.autoconfigure.HibernatePropertiesCustomizer;
import org.springframework.stereotype.Component;

@Component
public class TenantIdentifierResolver
    implements CurrentTenantIdentifierResolver<UUID>, HibernatePropertiesCustomizer {

  public static final UUID UNSCOPED_TENANT_ID = new UUID(0L, 0L);
  public static final UUID ROOT_TENANT_ID = new UUID(Long.MAX_VALUE, Long.MAX_VALUE);

  private static final ThreadLocal<UUID> TENANT_ID = new ThreadLocal<>();

  @Override
  public UUID resolveCurrentTenantIdentifier() {
    return TENANT_ID.get() != null ? TENANT_ID.get() : UNSCOPED_TENANT_ID;
  }

  @Override
  public boolean validateExistingCurrentSessions() {
    return false;
  }

  @Override
  public boolean isRoot(UUID tenantId) {
    return ROOT_TENANT_ID.equals(tenantId);
  }

  @Override
  public void customize(Map<String, Object> hibernateProperties) {
    hibernateProperties.put(MultiTenancySettings.MULTI_TENANT_IDENTIFIER_RESOLVER, this);
  }

  public void setTenantId(UUID tenantId) {
    TENANT_ID.set(tenantId);
  }

  public void clear() {
    TENANT_ID.remove();
  }
}
