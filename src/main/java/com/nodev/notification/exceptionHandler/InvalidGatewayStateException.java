package com.nodev.notification.exceptionHandler;

/**
 * An operation is not allowed in the gateway's current state (#20): for example making a
 * disabled gateway the default. The message is written for the tenant, so it is returned
 * as is. Mapped to 409.
 */
public class InvalidGatewayStateException extends RuntimeException {
    public InvalidGatewayStateException(String message) {
        super(message);
    }
}
