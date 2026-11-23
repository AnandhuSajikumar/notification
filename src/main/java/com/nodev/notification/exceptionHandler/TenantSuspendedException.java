package com.nodev.notification.exceptionHandler;

/**
 * The tenant exists but is not active (e.g. suspended), so it may not create keys
 * or send notifications. Mapped to 403.
 */
public class TenantSuspendedException extends RuntimeException {
    public TenantSuspendedException(Long tenantId) {
        super("Tenant " + tenantId + " is not active");
    }
}
