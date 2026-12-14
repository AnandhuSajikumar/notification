package com.nodev.notification.exceptionHandler;

import com.nodev.notification.bl.entity.enums.Channel;

/**
 * Two changes to the same tenant's default gateway for a medium raced, and this one lost at
 * the database's partial unique index (uq_gateway_default_per_medium). The other change won,
 * so the caller is told to look again and retry, not left with a raw constraint error.
 * Same idea as RequestInProgressException. Mapped to 409.
 */
public class DefaultGatewayConflictException extends RuntimeException {
    public DefaultGatewayConflictException(Channel medium) {
        super("The default gateway for " + medium + " was changed at the same time; please try again");
    }
}
