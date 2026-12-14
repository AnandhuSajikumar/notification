package com.nodev.notification.exceptionHandler;

/**
 * The gateway was changed by another request between this request reading it and saving it
 * (optimistic locking, V19). Settings and credentials are replaced by separate operations, each
 * validated against the other half as it was read, so a stale write must not go through.
 * Same idea as DefaultGatewayConflictException and RequestInProgressException: the caller is told
 * to reload and retry. Mapped to 409.
 */
public class GatewayModifiedConcurrentlyException extends RuntimeException {
    public GatewayModifiedConcurrentlyException(Long gatewayId) {
        super("Gateway " + gatewayId + " was changed by another request; reload it and try again");
    }
}
