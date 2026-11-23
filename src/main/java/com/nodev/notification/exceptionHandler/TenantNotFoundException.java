package com.nodev.notification.exceptionHandler;

/**
 * No tenant exists with the given id. The tenant id always comes from an
 * authenticated source (API key or session), so hitting this is a data problem,
 * not a caller mistake - it is deliberately not mapped to a friendly 4xx.
 */
public class TenantNotFoundException extends RuntimeException {
    public TenantNotFoundException(Long tenantId) {
        super("No tenant found with id " + tenantId);
    }
}
