package com.nodev.notification.exceptionHandler;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * The request's variables do not satisfy the template: some placeholders have no value
 * (absent, null, or blank), and/or some values have an unsupported type (#13, #40).
 * ALL problems are reported together so a producer can fix everything in one round trip.
 * Replaces MissingVariablesException, which could only report the first kind.
 */
public class InvalidVariablesException extends RuntimeException {

    private final List<String> missing;
    private final List<String> unsupportedType;

    public InvalidVariablesException(Collection<String> missing, Collection<String> unsupportedType) {
        super(buildMessage(missing, unsupportedType));
        this.missing = List.copyOf(missing);
        this.unsupportedType = List.copyOf(unsupportedType);
    }

    public List<String> getMissing() {
        return missing;
    }

    public List<String> getUnsupportedType() {
        return unsupportedType;
    }

    private static String buildMessage(Collection<String> missing, Collection<String> unsupportedType) {
        List<String> parts = new ArrayList<>();
        if (!missing.isEmpty()) {
            parts.add("missing or blank: " + String.join(", ", missing));
        }
        if (!unsupportedType.isEmpty()) {
            parts.add("unsupported type (only text, numbers and true/false are allowed): "
                    + String.join(", ", unsupportedType));
        }
        return "Invalid variables - " + String.join("; ", parts);
    }
}
