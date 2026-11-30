package com.nodev.notification.bl.template;

import com.nodev.notification.exceptionHandler.InvalidVariablesException;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * The ONE place that decides whether a request's variables satisfy a template's
 * placeholders, and how a value becomes text. The API door check (against the
 * placeholder list stored on the version) and ParsedText.render (against the parsed
 * text) both call validate(), so the two can never drift apart.
 *
 * Rules (#13, #40):
 *  - a placeholder with no value, a null value, or a blank string is MISSING;
 *  - only text, numbers (finite) and true/false are supported; anything else
 *    (objects, arrays, ...) is UNSUPPORTED;
 *  - extra values the template does not use are ignored;
 *  - every problem is collected and reported together.
 */
public final class TemplateVariables {

    private TemplateVariables() {
    }

    public static void validate(Collection<String> placeholders, Map<String, Object> values) {
        List<String> missing = new ArrayList<>();
        List<String> unsupported = new ArrayList<>();

        for (String name : placeholders) {
            Object value = values == null ? null : values.get(name);

            if (value == null || (value instanceof String text && text.isBlank())) {
                missing.add(name);
            } else if (!isSupported(value)) {
                unsupported.add(name);
            }
        }

        if (!missing.isEmpty() || !unsupported.isEmpty()) {
            throw new InvalidVariablesException(missing, unsupported);
        }
    }

    /**
     * Converts an already-validated value to text. Numbers are always written in plain
     * decimal form: Java would print a large double as "1.0E10", which a customer must
     * never see. Formatting (currency, grouping, dates) is the producer's job - it should
     * send an already-formatted string.
     */
    public static String toText(Object value) {
        if (value instanceof String text) {
            return text;
        }
        if (value instanceof Boolean flag) {
            return flag.toString();
        }
        if (value instanceof BigDecimal decimal) {
            return decimal.toPlainString();
        }
        if (value instanceof Double || value instanceof Float) {
            return new BigDecimal(value.toString()).toPlainString();
        }
        if (value instanceof Number number) {
            return number.toString();   // Integer, Long, BigInteger, ...
        }
        throw new IllegalArgumentException("Unsupported variable type: " + value.getClass().getName());
    }

    private static boolean isSupported(Object value) {
        if (value instanceof String || value instanceof Boolean) {
            return true;
        }
        if (value instanceof Number number) {
            // NaN and infinity have no sensible plain-decimal text.
            return Double.isFinite(number.doubleValue());
        }
        return false;
    }
}
