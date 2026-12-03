package com.nodev.notification.bl.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;

/** SHA-256 of a string as 64 lowercase hex characters. Not for API keys: those go through ApiKeyHasher. */
final class Sha256Hex {

    private Sha256Hex() {
    }

    static String of(String input) {
        Objects.requireNonNull(input, "input must not be null");
        try {
            // A fresh MessageDigest per call: the class is not thread-safe.
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is required but not available", e);
        }
    }
}
