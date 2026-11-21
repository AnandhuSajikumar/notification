package com.nodev.notification.exceptionHandler;

/**
 * Thrown when code asks for the current tenant and none was set. This is a
 * programming error (an entry point forgot to establish the tenant), not a
 * caller mistake, so it is deliberately not mapped to a friendly 4xx: it should
 * surface as a loud internal error, never as "no tenant, so no filtering".
 */
public class TenantNotSetException extends RuntimeException {
    public TenantNotSetException() {
        super("No tenant is set for the current thread. An entry point must establish the tenant "
                + "(API key check, session, Kafka message, or runAs) before tenant-scoped work runs.");
    }
}
