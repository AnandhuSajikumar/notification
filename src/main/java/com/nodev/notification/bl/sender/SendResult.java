package com.nodev.notification.bl.sender;

/**
 * What a sender reports after trying to hand a message to a provider (#15).
 * Expected failures are returned as results, never thrown.
 *
 * Accepted means the provider TOOK the message, not that the person received it.
 * Delivery confirmation arrives later through webhooks (#42).
 */
public sealed interface SendResult
        permits SendResult.Accepted, SendResult.TemporaryFailure, SendResult.PermanentFailure {

    // Matches the failure_reason column (500).
    int MAX_REASON_LENGTH = 500;

    /** The provider accepted the message. providerMessageId may be null (SMTP gives none). */
    record Accepted(String providerMessageId) implements SendResult {
    }

    /** Trying again later can work: timeout, provider 5xx, throttled. */
    record TemporaryFailure(String reason) implements SendResult {
        public TemporaryFailure {
            reason = cleanReason(reason);
        }
    }

    /** Retrying will fail the same way: invalid address, rejected credentials, no default gateway. */
    record PermanentFailure(String reason) implements SendResult {
        public PermanentFailure {
            reason = cleanReason(reason);
        }
    }

    private static String cleanReason(String reason) {
        if (reason == null || reason.isBlank()) {
            return "No reason given";
        }
        String trimmed = reason.strip();
        return trimmed.length() <= MAX_REASON_LENGTH
                ? trimmed
                : trimmed.substring(0, MAX_REASON_LENGTH);
    }
}
