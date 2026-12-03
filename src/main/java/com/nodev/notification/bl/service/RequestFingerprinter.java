package com.nodev.notification.bl.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A hash of a send request's meaning, stored next to its idempotency key (#37): the same key
 * with the same fingerprint is a producer retry, with a different one a conflicting reuse.
 *
 * What is hashed is the request in canonical form: the template key, the recipient id as
 * supplied, the NORMALISED contact details, and the variables - map entries in sorted key order
 * at every level, so the order a producer happens to write them in does not matter. The
 * idempotency key itself is not part of it.
 */
@Component
public class RequestFingerprinter {

    private final ObjectMapper canonicalMapper;

    public RequestFingerprinter(ObjectMapper objectMapper) {
        // A copy, so the application's own mapper is left alone.
        this.canonicalMapper = objectMapper.copy().configure(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS, true);
    }

    public String fingerprint(String templateKey, String recipientId, ContactDetails contact,
                              Map<String, Object> variables) {
        Map<String, Object> canonical = new LinkedHashMap<>();   // fixed key order
        canonical.put("templateKey", templateKey);
        canonical.put("recipientId", recipientId);
        canonical.put("email", contact.email());
        canonical.put("phone", contact.phone());
        canonical.put("pushToken", contact.pushToken());
        canonical.put("variables", variables);

        try {
            return Sha256Hex.of(canonicalMapper.writeValueAsString(canonical));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not build the request fingerprint", e);
        }
    }
}
