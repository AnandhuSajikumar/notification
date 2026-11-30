package com.nodev.notification.exceptionHandler;

/**
 * Template text is malformed: an unclosed {{, an empty or invalid placeholder name.
 * Raised when a version is published (#14), never at send time, and mapped to 400
 * because the tenant wrote the template. The message says where the problem is.
 */
public class TemplateSyntaxException extends RuntimeException {
    public TemplateSyntaxException(String message) {
        super(message);
    }
}
