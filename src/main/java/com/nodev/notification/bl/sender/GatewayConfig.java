package com.nodev.notification.bl.sender;

import java.util.Map;

/**
 * What an adapter needs from a tenant's gateway to send: the non-secret settings
 * (host, port, sender id, From address...) and the DECRYPTED credentials.
 *
 * Built by the sender (via the gateway resolver) just before the call, and never
 * stored or logged: the credentials exist in plain form only for the length of one send.
 * The adapter never reads the database or decrypts anything itself.
 */
public record GatewayConfig(Map<String, Object> settings, Map<String, String> credentials) {

    public GatewayConfig {
        settings = settings == null ? Map.of() : Map.copyOf(settings);        // immutable copy
        credentials = credentials == null ? Map.of() : Map.copyOf(credentials);
    }

    // The default toString would print the credentials. Convention 13: never.
    @Override
    public String toString() {
        return "GatewayConfig[settingKeys=" + settings.keySet()
                + ", credentialCount=" + credentials.size() + "]";
    }
}
