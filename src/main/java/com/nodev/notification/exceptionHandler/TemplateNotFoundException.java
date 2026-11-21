package com.nodev.notification.exceptionHandler;

/**
 * The template key is unknown for this tenant, or the template is archived.
 * Both are "reject at the door" (#13), and the caller gets the same answer
 * either way.
 */
public class TemplateNotFoundException extends RuntimeException {
    public TemplateNotFoundException(String templateKey) {
        super("No active template with key '" + templateKey + "'");
    }
}
