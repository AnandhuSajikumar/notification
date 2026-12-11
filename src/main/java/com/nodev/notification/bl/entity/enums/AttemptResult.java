package com.nodev.notification.bl.entity.enums;

/**
 * The three outcomes a sender can report (#15).
 * ACCEPTED: the provider took the message. This is NOT delivery; delivery is confirmed
 *           later by webhooks.
 * TEMPORARY_FAILURE: trying again later can work (timeout, provider briefly down, throttled).
 * PERMANENT_FAILURE: retrying will fail the same way (invalid address, rejected credentials,
 *                    no default gateway) - goes straight to a failed notification, no retries.
 */
public enum AttemptResult {
    ACCEPTED, TEMPORARY_FAILURE, PERMANENT_FAILURE
}
