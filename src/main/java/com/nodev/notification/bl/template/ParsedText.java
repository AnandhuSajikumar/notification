package com.nodev.notification.bl.template;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.UnaryOperator;

/**
 * Template text that has been parsed successfully. It can only be created by
 * TemplateEngine.parse, which rejects malformed text, so holding a ParsedText IS the
 * proof that the text is valid - "was this validated?" is answered by the type.
 * Immutable.
 */
public final class ParsedText {

    sealed interface Segment permits Literal, Placeholder {
    }

    record Literal(String text) implements Segment {
    }

    record Placeholder(String name) implements Segment {
    }

    private final List<Segment> segments;
    private final Set<String> placeholders;

    // Package-private: only TemplateEngine builds these.
    ParsedText(List<Segment> segments) {
        this.segments = List.copyOf(segments);

        // LinkedHashSet: each name once, in order of first appearance.
        Set<String> names = new LinkedHashSet<>();
        for (Segment segment : segments) {
            if (segment instanceof Placeholder placeholder) {
                names.add(placeholder.name());
            }
        }
        this.placeholders = Collections.unmodifiableSet(names);
    }

    /** The distinct placeholder names, in order of first appearance. */
    public Set<String> placeholders() {
        return placeholders;
    }

    /** Fills the placeholders with no escaping (e.g. SMS, email subject). */
    public String render(Map<String, Object> values) {
        return render(values, UnaryOperator.identity());
    }

    /**
     * Fills the placeholders. The escaper is applied to each VALUE as it is inserted and
     * never to the template's own literal text - escaping the finished text would also
     * escape the author's own markup. Fails (before building anything) if any value is
     * missing or of an unsupported type, so a half-filled message can never be produced.
     */
    public String render(Map<String, Object> values, UnaryOperator<String> escaper) {
        Objects.requireNonNull(escaper, "escaper must not be null");

        TemplateVariables.validate(placeholders, values);

        StringBuilder result = new StringBuilder();
        for (Segment segment : segments) {
            switch (segment) {
                case Literal literal -> result.append(literal.text());
                case Placeholder placeholder ->
                        result.append(escaper.apply(TemplateVariables.toText(values.get(placeholder.name()))));
            }
        }
        return result.toString();
    }
}
