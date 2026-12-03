package com.nodev.notification.bl.service;

import com.nodev.notification.bl.entity.enums.Channel;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Puts contact details into one canonical form, so the same address always gives the same
 * subscriber, the same derived id and the same request fingerprint (#35).
 *  - email: trimmed and lower-cased
 *  - phone: trimmed, with spaces, hyphens, dots and parentheses removed (a leading + is kept)
 *  - push token: trimmed (case matters)
 * Phone numbers are not validated or converted to E.164: that is not decided yet.
 */
@Component
public class RecipientNormalizer {

    /** Reserved: producers cannot choose recipient ids that start with this (see CreateNotificationRequest). */
    public static final String DERIVED_ID_PREFIX = "addr:";

    // 32 hex characters = 128 bits: collisions are not a practical concern, and the whole id
    // (5 + 32) fits the 64-character recipient_id column, which a raw email address might not.
    private static final int DERIVED_HASH_LENGTH = 32;

    private static final Pattern PHONE_SEPARATORS = Pattern.compile("[\\s\\-().]");

    public ContactDetails normalize(String email, String phone, String pushToken) {
        return new ContactDetails(normalizeEmail(email), normalizePhone(phone), normalizePushToken(pushToken));
    }

    /**
     * The recipient id used when a request supplies none (#35): "addr:" plus a hash of the
     * address. Hashed so the id fits the column and so no personal data ends up in ids, logs
     * and Redis keys. The kind is part of the hash, and SMS and WhatsApp both use the phone
     * number, so one phone number is one subscriber whichever of the two is used.
     */
    public String deriveId(Channel channel, String normalizedAddress) {
        String kind = switch (channel) {
            case EMAIL -> "email";
            case SMS, WHATSAPP -> "phone";
            case PUSH -> "push";
        };
        return DERIVED_ID_PREFIX + Sha256Hex.of(kind + ":" + normalizedAddress).substring(0, DERIVED_HASH_LENGTH);
    }

    private static String normalizeEmail(String email) {
        return email == null ? null : email.strip().toLowerCase(Locale.ROOT);
    }

    private static String normalizePhone(String phone) {
        return phone == null ? null : PHONE_SEPARATORS.matcher(phone.strip()).replaceAll("");
    }

    private static String normalizePushToken(String pushToken) {
        return pushToken == null ? null : pushToken.strip();
    }
}
