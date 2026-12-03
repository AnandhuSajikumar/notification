package com.nodev.notification.bl.template;

import com.nodev.notification.exceptionHandler.TemplateSyntaxException;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * The one template engine, shared by every channel (#39, #40). It knows only text and
 * {{name}} placeholders - nothing about channels, escaping or message shape; those
 * belong to the per-medium builders.
 *
 * A template can do exactly one thing: name a variable. No logic, no loops, no nesting,
 * no raw (unescaped) output, so there is nothing for a tenant to inject.
 *
 * Syntax:
 *  - {{name}}, name = letter or underscore, then letters, digits, underscores; case-sensitive
 *  - spaces just inside the braces are ignored: {{ code }} means code
 *  - a lone { or } or }} is plain text; there is no way to write a literal {{ (kept out
 *    of the first version on purpose)
 */
@Component
public class TemplateEngine {

    private static final String OPEN = "{{";
    private static final String CLOSE = "}}";
    private static final Pattern VALID_NAME = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");

    /** Parses the text, or throws TemplateSyntaxException saying where it is malformed. */
    public ParsedText parse(String text) {
        Objects.requireNonNull(text, "text must not be null");

        List<ParsedText.Segment> segments = new ArrayList<>();
        int position = 0;

        while (position < text.length()) {
            int open = text.indexOf(OPEN, position);

            if (open < 0) {
                // No more placeholders: the rest is plain text.
                segments.add(new ParsedText.Literal(text.substring(position)));
                break;
            }

            if (open > position) {
                segments.add(new ParsedText.Literal(text.substring(position, open)));
            }

            int close = text.indexOf(CLOSE, open + OPEN.length());
            if (close < 0) {
                throw new TemplateSyntaxException(
                        "Unclosed placeholder: '{{' at position " + open + " has no matching '}}'");
            }

            String name = text.substring(open + OPEN.length(), close).strip();
            requireValidName(name, open);

            segments.add(new ParsedText.Placeholder(name));
            position = close + CLOSE.length();
        }

        return new ParsedText(segments);
    }

    /** The one definition of a valid placeholder / variable name (#41). */
    public static boolean isValidName(String name) {
        return VALID_NAME.matcher(name).matches();
    }

    private static void requireValidName(String name, int position) {
        if (name.isEmpty()) {
            throw new TemplateSyntaxException("Empty placeholder name at position " + position);
        }
        if (!isValidName(name)) {
            throw new TemplateSyntaxException("Invalid placeholder name '" + name + "' at position " + position
                    + ": use letters, digits and underscores, starting with a letter or underscore");
        }
    }
}
