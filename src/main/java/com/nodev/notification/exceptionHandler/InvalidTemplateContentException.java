package com.nodev.notification.exceptionHandler;

/** A template's content does not have the shape its channel requires (#14, #22). Mapped to 400. */
public class InvalidTemplateContentException extends RuntimeException {
    public InvalidTemplateContentException(String message) {
        super(message);
    }
}
