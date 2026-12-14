package com.nodev.notification.bl.sender;

import java.util.Objects;

/**
 * What the gateway resolver hands to a sender: which gateway was picked (recorded on the
 * delivery attempt), which provider type it is (picks the adapter), and the decrypted
 * settings and credentials the adapter needs to send.
 *
 * Holds plain credentials, so it lives only for the length of one send and is never stored.
 */
public record ResolvedGateway(Long gatewayId, String providerType, GatewayConfig config) {

    public ResolvedGateway {
        Objects.requireNonNull(gatewayId, "gatewayId must not be null");
        Objects.requireNonNull(providerType, "providerType must not be null");
        Objects.requireNonNull(config, "config must not be null");
    }

    // GatewayConfig already masks its credentials; spelled out so nobody has to check that.
    @Override
    public String toString() {
        return "ResolvedGateway[gatewayId=" + gatewayId + ", providerType=" + providerType
                + ", config=" + config + "]";
    }
}
