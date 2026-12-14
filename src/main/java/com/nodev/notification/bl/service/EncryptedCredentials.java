package com.nodev.notification.bl.service;

/**
 * The two values stored on a gateway row: gateways.credentials_encrypted and
 * gateways.encryption_key_version. Produced by CredentialCipher.encrypt.
 */
public record EncryptedCredentials(String ciphertext, int keyVersion) {

    // Not plaintext, but there is no reason for it to reach a log either.
    @Override
    public String toString() {
        return "EncryptedCredentials[keyVersion=" + keyVersion + "]";
    }
}
