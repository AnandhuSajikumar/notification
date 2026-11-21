package com.nodev.notification.exceptionHandler;

/**
 * Two requests with the same tenant and idempotency key raced, and this one lost
 * at the database's unique constraint (#37). The winner is still being processed,
 * so the loser is told to try again shortly (409) instead of creating a duplicate.
 *
 * Replaces DuplicateNotificationException, whose "already exists = conflict" meaning
 * no longer holds: a finished duplicate now gets the original response.
 */
public class RequestInProgressException extends RuntimeException {
    public RequestInProgressException(String idempotencyKey) {
        super("A request with idempotency key '" + idempotencyKey + "' is already being processed");
    }
}
