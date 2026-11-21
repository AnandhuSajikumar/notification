package com.nodev.notification.exceptionHandler;

/**
 * The idempotency key already belongs to a notification, but the new request's
 * fingerprint differs from the original's (#37). Same key + same request is a
 * retry and gets the original response; same key + a different request is a
 * producer bug, answered with a 422.
 */
public class IdempotencyKeyReuseException extends RuntimeException {
    public IdempotencyKeyReuseException(String idempotencyKey) {
        super("Idempotency key '" + idempotencyKey + "' was already used with a different request");
    }
}
