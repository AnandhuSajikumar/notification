package com.nodev.notification.bl.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.util.Base64;

@Component
@RequiredArgsConstructor
public class ApiKeyGenerator {

    private static final String KEY_PREFIX = "ntf_";
    private static final int RANDOM_BYTES = 32;      // 256 bits
    private static final int DISPLAY_RANDOM_CHARS = 6;

    private final SecureRandom secureRandom = new SecureRandom();

    private final  ApiKeyHasher hasher;

    public GeneratedApiKey generate(){
        byte[] randomBytes = new byte[RANDOM_BYTES];
        secureRandom.nextBytes(randomBytes);

        String randomPart = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);

        String rawKey = KEY_PREFIX + randomPart;
        String displayPrefix = rawKey.substring(0, KEY_PREFIX.length() + DISPLAY_RANDOM_CHARS);

        return new GeneratedApiKey(rawKey, displayPrefix, hasher.hash(rawKey));
    }
}
