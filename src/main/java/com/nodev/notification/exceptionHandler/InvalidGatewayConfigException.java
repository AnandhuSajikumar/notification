package com.nodev.notification.exceptionHandler;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * A gateway's settings or credentials were rejected by its provider adapter (#19, #20):
 * missing or blank fields, wrong types, unknown fields, or a provider-specific rule.
 * ALL problems are reported together so the tenant can fix everything in one round trip
 * (same idea as InvalidVariablesException). Mapped to 400, because the tenant wrote the values.
 *
 * Adapters must name fields in their problems and never include a value, so the message
 * is safe to return to the caller and to log.
 */
public class InvalidGatewayConfigException extends RuntimeException {

    private final List<String> problems;

    public InvalidGatewayConfigException(Collection<String> problems) {
        super(buildMessage(problems));
        this.problems = List.copyOf(problems);
    }

    public List<String> getProblems() {
        return problems;
    }

    private static String buildMessage(Collection<String> problems) {
        return "Invalid gateway configuration - " + String.join("; ", new ArrayList<>(problems));
    }
}
