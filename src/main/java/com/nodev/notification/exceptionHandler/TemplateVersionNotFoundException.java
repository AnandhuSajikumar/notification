package com.nodev.notification.exceptionHandler;

/** The template has no version with this number. Mapped to 404. */
public class TemplateVersionNotFoundException extends RuntimeException {
    public TemplateVersionNotFoundException(String templateKey, int versionNumber) {
        super("Template '" + templateKey + "' has no version " + versionNumber);
    }
}
