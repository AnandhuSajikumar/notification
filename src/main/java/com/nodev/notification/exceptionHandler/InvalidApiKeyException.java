package com.nodev.notification.exceptionHandler;

/**
 * The request has no usable API key: the header is missing or malformed, the key is
 * unknown, or the key has been revoked. Mapped to 401.
 *
 * The message is deliberately the same for every cause, so a caller cannot tell
 * "this key never existed" from "this key used to exist and was revoked".
 */
public class InvalidApiKeyException extends RuntimeException {
    public InvalidApiKeyException() {
        super("Invalid or missing API key");
    }
}
