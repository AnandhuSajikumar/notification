package com.nodev.notification.exceptionHandler;

import java.util.Collection;
import java.util.List;

/**
 * The request did not supply a value (or supplied an empty one) for one or more
 * placeholders the pinned template version needs (#13). The names are kept so the
 * producer can see exactly what to fix.
 */
public class MissingVariablesException extends RuntimeException {

    private final List<String> missing;

    public MissingVariablesException(Collection<String> missing) {
        super("Missing values for placeholders: " + String.join(", ", missing));
        this.missing = List.copyOf(missing);
    }

    public List<String> getMissing() {
        return missing;
    }
}
