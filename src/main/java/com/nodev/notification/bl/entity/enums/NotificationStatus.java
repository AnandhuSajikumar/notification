package com.nodev.notification.bl.entity.enums;

/**
 * DELIVERED and BOUNCED are gone: they only existed for delivery webhooks,
 * which are not being built. A temporary failure waiting for a retry is
 * visible in the delivery attempts, so it needs no status of its own.
 */
public enum NotificationStatus {
    PENDING, DISPATCHED, SENT, FAILED
}
