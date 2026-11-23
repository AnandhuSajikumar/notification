package com.nodev.notification.bl.service;

import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;

@Component
public class ApiKeyHasher {
    private static final String ALGORITHM = "SHA-256";

    public String hash(String rawKey){
        Objects.requireNonNull(rawKey, "rawKey must not be null");

        byte[] hashBytes = newDigest().digest(rawKey.getBytes(StandardCharsets.UTF_8));
        return HexFormat.of().formatHex(hashBytes);
    }

    private static MessageDigest newDigest(){
        try{
            return MessageDigest.getInstance(ALGORITHM);
        }
        catch(NoSuchAlgorithmException e){
            throw new IllegalStateException(ALGORITHM + " is required but not available", e);
        }
    }
}
