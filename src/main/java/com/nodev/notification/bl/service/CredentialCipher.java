package com.nodev.notification.bl.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nodev.notification.exceptionHandler.CredentialCipherException;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * The ONE place gateway credentials are encrypted and decrypted: gateway creation calls
 * encrypt, the gateway resolver calls decrypt. Keeping both halves together means the
 * algorithm, the stored format and the key handling cannot drift apart.
 *
 * AES-256-GCM, a fresh random 12-byte nonce for every encryption. Stored value:
 *   Base64( nonce (12 bytes) + ciphertext + GCM tag (16 bytes) )
 * GCM detects tampering: a modified value fails to decrypt instead of returning garbage.
 *
 * The tenant id is bound in as "associated data": it is not stored in the value, but it
 * must be the same on decrypt, so a ciphertext copied into another tenant's gateway row
 * will not decrypt.
 *
 * Keys are 32 bytes, Base64-encoded, one per key version. New values use the current
 * version; old rows still decrypt with the version they were saved under (rotation).
 * The keys come from outside the database (environment variables); how they are read
 * from properties is wired up in the gateway work, not here.
 *
 * Never log credentials, plaintext or keys. Failure messages here are deliberately generic.
 *
 * Thread-safe: the keys are immutable after construction, SecureRandom and ObjectMapper are
 * safe to share, and a fresh Cipher is created for every call. It holds no mutable state.
 *
 * Failures at runtime are CredentialCipherException. A bad key at construction is an
 * IllegalArgumentException: a startup misconfiguration that should stop the application.
 */
public class CredentialCipher {

    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int KEY_BYTES = 32;      // AES-256
    private static final int NONCE_BYTES = 12;    // the standard size for GCM
    private static final int TAG_BITS = 128;

    private static final TypeReference<Map<String, String>> CREDENTIAL_MAP = new TypeReference<>() {
    };

    private final SecureRandom secureRandom = new SecureRandom();
    private final ObjectMapper objectMapper = new ObjectMapper();

    private final int currentKeyVersion;
    private final Map<Integer, SecretKeySpec> keys;

    public CredentialCipher(int currentKeyVersion, Map<Integer, String> base64Keys) {
        Objects.requireNonNull(base64Keys, "keys must not be null");

        Map<Integer, SecretKeySpec> decoded = new HashMap<>();
        base64Keys.forEach((version, base64) -> decoded.put(version, toKey(version, base64)));

        if (!decoded.containsKey(currentKeyVersion)) {
            throw new IllegalArgumentException("No key configured for the current key version " + currentKeyVersion);
        }
        this.currentKeyVersion = currentKeyVersion;
        this.keys = Map.copyOf(decoded);
    }

    /** Encrypts with the current key version. The result is what the gateway row stores. */
    public EncryptedCredentials encrypt(Long tenantId, Map<String, String> credentials) {
        Objects.requireNonNull(tenantId, "tenantId must not be null");
        Objects.requireNonNull(credentials, "credentials must not be null");

        try {
            byte[] plaintext = objectMapper.writeValueAsBytes(credentials);

            byte[] nonce = new byte[NONCE_BYTES];
            secureRandom.nextBytes(nonce);

            // A fresh Cipher per call: the class is not thread-safe.
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, keys.get(currentKeyVersion), new GCMParameterSpec(TAG_BITS, nonce));
            cipher.updateAAD(associatedData(tenantId));
            byte[] encrypted = cipher.doFinal(plaintext);

            byte[] stored = ByteBuffer.allocate(nonce.length + encrypted.length)
                    .put(nonce).put(encrypted).array();

            return new EncryptedCredentials(Base64.getEncoder().encodeToString(stored), currentKeyVersion);
        } catch (GeneralSecurityException | JsonProcessingException e) {
            throw new CredentialCipherException("Could not encrypt credentials", e);
        }
    }

    /**
     * Decrypts a stored value with the key version it was saved under. Fails (never returns
     * partial data) if the value was altered, the key version is unknown, or the tenant
     * is not the one it was encrypted for.
     */
    public Map<String, String> decrypt(Long tenantId, String ciphertext, int keyVersion) {
        Objects.requireNonNull(tenantId, "tenantId must not be null");
        Objects.requireNonNull(ciphertext, "ciphertext must not be null");

        SecretKeySpec key = keys.get(keyVersion);
        if (key == null) {
            throw new CredentialCipherException("No key configured for key version " + keyVersion);
        }

        try {
            byte[] stored = Base64.getDecoder().decode(ciphertext);
            if (stored.length <= NONCE_BYTES) {
                throw new CredentialCipherException("Stored credentials are malformed");
            }

            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, stored, 0, NONCE_BYTES));
            cipher.updateAAD(associatedData(tenantId));
            byte[] plaintext = cipher.doFinal(stored, NONCE_BYTES, stored.length - NONCE_BYTES);

            return objectMapper.readValue(plaintext, CREDENTIAL_MAP);
        } catch (GeneralSecurityException | IllegalArgumentException | IOException e) {
            // Deliberately generic, and no cause message: it must not hint at the content.
            throw new CredentialCipherException("Could not decrypt credentials (wrong key, wrong tenant, or altered value)");
        }
    }

    private static byte[] associatedData(Long tenantId) {
        return ("tenant:" + tenantId).getBytes(StandardCharsets.UTF_8);
    }

    private static SecretKeySpec toKey(int version, String base64) {
        byte[] raw;
        try {
            raw = Base64.getDecoder().decode(base64);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Key version " + version + " is not valid Base64");
        }
        if (raw.length != KEY_BYTES) {
            throw new IllegalArgumentException("Key version " + version + " must be " + KEY_BYTES + " bytes");
        }
        return new SecretKeySpec(raw, "AES");
    }
}
