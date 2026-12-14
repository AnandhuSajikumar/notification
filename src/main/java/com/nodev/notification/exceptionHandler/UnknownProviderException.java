package com.nodev.notification.exceptionHandler;

import com.nodev.notification.bl.entity.enums.Channel;

/**
 * The tenant asked for a provider the platform does not support for that medium (#18).
 * Tenants can only pick from the fixed list of adapters in code. Mapped to 400.
 */
public class UnknownProviderException extends RuntimeException {
    public UnknownProviderException(Channel medium, String providerType) {
        super("No provider '" + providerType + "' is available for " + medium);
    }
}
