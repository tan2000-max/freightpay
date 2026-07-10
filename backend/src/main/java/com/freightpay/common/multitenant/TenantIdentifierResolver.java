package com.freightpay.common.multitenant;

import java.util.Map;
import org.hibernate.cfg.MultiTenancySettings;
import org.hibernate.context.spi.CurrentTenantIdentifierResolver;
import org.springframework.boot.hibernate.autoconfigure.HibernatePropertiesCustomizer;
import org.springframework.stereotype.Component;

@Component
public class TenantIdentifierResolver
    implements CurrentTenantIdentifierResolver<Long>, HibernatePropertiesCustomizer {

  public static final Long UNSCOPED_TENANT_ID = 0L;
  public static final Long ROOT_TENANT_ID = Long.MAX_VALUE;

  private static final ThreadLocal<Long> TENANT_ID = new ThreadLocal<>();

  @Override
  public Long resolveCurrentTenantIdentifier() {
    return TENANT_ID.get() != null ? TENANT_ID.get() : UNSCOPED_TENANT_ID;
  }

  @Override
  public boolean validateExistingCurrentSessions() {
    return false;
  }

  @Override
  public boolean isRoot(Long tenantId) {
    return ROOT_TENANT_ID.equals(tenantId);
  }

  @Override
  public void customize(Map<String, Object> hibernateProperties) {
    hibernateProperties.put(MultiTenancySettings.MULTI_TENANT_IDENTIFIER_RESOLVER, this);
  }

  public void setTenantId(Long tenantId) {
    TENANT_ID.set(tenantId);
  }

  public void clear() {
    TENANT_ID.remove();
  }
}
