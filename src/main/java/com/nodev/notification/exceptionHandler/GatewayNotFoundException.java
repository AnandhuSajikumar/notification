package com.nodev.notification.exceptionHandler;

/**
 * No gateway with this id for this tenant (#20). Mapped to 404. Lookups always include the
 * tenant, so another tenant's gateway gives exactly the same answer as one that does not
 * exist: a caller can never tell the two apart.
 */
public class GatewayNotFoundException extends RuntimeException {
    public GatewayNotFoundException(Long gatewayId) {
        super("No gateway found with id " + gatewayId);
    }
}
