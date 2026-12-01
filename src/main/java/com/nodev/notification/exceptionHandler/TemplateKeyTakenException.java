package com.nodev.notification.exceptionHandler;

/** The tenant already has a template (active or archived) with this key (#21, #23). Mapped to 409. */
public class TemplateKeyTakenException extends RuntimeException {
    public TemplateKeyTakenException(String templateKey) {
        super("A template with key '" + templateKey + "' already exists (archived templates keep their key reserved)");
    }
}
