package com.nodev.notification.exceptionHandler;

/** The template type is not in the platform's catalogue (#5, #23). Mapped to 400. */
public class UnknownTemplateTypeException extends RuntimeException {
    public UnknownTemplateTypeException(String identifier) {
        super("Unknown template type '" + identifier + "'");
    }
}
