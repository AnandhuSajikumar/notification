package com.nodev.notification.exceptionHandler;

/**
 * A message rendered longer than its medium's configured maximum (#46). Raised at build
 * time, when the variables are known, so it is not an HTTP error: the delivery pipeline
 * records it as a permanent failure with this message (#15), since retrying would render
 * the same text again.
 */
public class MessageTooLongException extends RuntimeException {
    public MessageTooLongException(int length, int maxLength) {
        super("Message is " + length + " characters, longer than the allowed maximum of " + maxLength);
    }
}
