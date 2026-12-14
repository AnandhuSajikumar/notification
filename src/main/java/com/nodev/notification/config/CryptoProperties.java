package com.nodev.notification.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Map;

/**
 * Settings for CredentialCipher, bound from application.properties:
 *   notification.crypto.current-key-version=1
 *   notification.crypto.keys.1=${CREDENTIAL_KEY_V1}
 * Each key is 32 random bytes, Base64-encoded, and comes from an environment variable, never
 * from the repository. To rotate: add keys.2, move current-key-version to 2, and keep key 1 so
 * rows saved under it can still be decrypted.
 */
@ConfigurationProperties(prefix = "notification.crypto")
public record CryptoProperties(int currentKeyVersion, Map<Integer, String> keys) {

    public CryptoProperties {
        keys = keys == null ? Map.of() : Map.copyOf(keys);
    }

    // The default toString would print the keys. Convention 13: never.
    @Override
    public String toString() {
        return "CryptoProperties[currentKeyVersion=" + currentKeyVersion + ", keyVersions=" + keys.keySet() + "]";
    }
}
