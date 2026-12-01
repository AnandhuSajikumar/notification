package com.nodev.notification.exceptionHandler;

/**
 * An operation is not allowed in the version's current state (#24): editing or publishing a
 * non-draft, making a non-published version live, archiving the live version. The message is
 * written for the tenant, so it is returned as is. Mapped to 409.
 */
public class InvalidTemplateStateException extends RuntimeException {
    public InvalidTemplateStateException(String message) {
        super(message);
    }
}
