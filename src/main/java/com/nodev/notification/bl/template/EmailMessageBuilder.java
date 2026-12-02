package com.nodev.notification.bl.template;

import com.nodev.notification.bl.entity.enums.Channel;
import com.nodev.notification.exceptionHandler.InvalidTemplateContentException;
import com.nodev.notification.exceptionHandler.TemplateSyntaxException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;

@Component
@RequiredArgsConstructor
public class EmailMessageBuilder implements MessageBuilder<EmailMessage> {

    static final String SUBJECT = "subject";
    static final String HTML_BODY = "htmlBody";
    static final String TEXT_BODY = "textBody";

    private static final Set<String> ALLOWED_FIELDS = Set.of(SUBJECT, HTML_BODY, TEXT_BODY);


    private static final Pattern LINE_BREAKS = Pattern.compile("[\\r\\n\\u0085\\u2028\\u2029]+");

    private final TemplateEngine engine;

    @Override
    public Channel channel() {
        return Channel.EMAIL;
    }

    @Override
    public Set<String> validate(Map<String, Object> content) {
        if (content == null || content.isEmpty()) {
            throw new InvalidTemplateContentException("Email content must not be empty");
        }
        rejectUnknownFields(content);

        String subject = optionalText(content, SUBJECT);
        String htmlBody = optionalText(content, HTML_BODY);
        String textBody = optionalText(content, TEXT_BODY);

        if (subject == null) {
            throw new InvalidTemplateContentException("Email content needs a '" + SUBJECT + "'");
        }
        if (htmlBody == null && textBody == null) {
            throw new InvalidTemplateContentException(
                    "Email content needs '" + HTML_BODY + "', '" + TEXT_BODY + "', or both");
        }

        // Fixed field order, so the returned names are in a predictable order.
        Set<String> placeholders = new LinkedHashSet<>();
        placeholders.addAll(parse(SUBJECT, subject).placeholders());
        if (htmlBody != null) {
            placeholders.addAll(parse(HTML_BODY, htmlBody).placeholders());
        }
        if (textBody != null) {
            placeholders.addAll(parse(TEXT_BODY, textBody).placeholders());
        }
        return placeholders;
    }

    @Override
    public EmailMessage build(Map<String, Object> content, Map<String, Object> variables) {

        String subject = LINE_BREAKS
                .matcher(parse(SUBJECT, optionalText(content, SUBJECT)).render(variables))
                .replaceAll(" ")
                .trim();

        // Only the VALUES are escaped in the HTML body; the author's own markup is untouched.
        String htmlBody = renderIfPresent(content, HTML_BODY, variables, HtmlUtils::htmlEscape);
        String textBody = renderIfPresent(content, TEXT_BODY, variables, UnaryOperator.identity());

        return new EmailMessage(subject, htmlBody, textBody);
    }

    private String renderIfPresent(Map<String, Object> content, String field,
                                   Map<String, Object> variables, UnaryOperator<String> escaper) {
        String text = optionalText(content, field);
        return text == null ? null : parse(field, text).render(variables, escaper);
    }

    //object to String text
    private static String optionalText(Map<String, Object> content, String field) {
        Object value = content.get(field);
        if (value == null) {
            return null;
        }
        if (!(value instanceof String text)) {
            throw new InvalidTemplateContentException("'" + field + "' must be text");
        }
        if (text.isBlank()) {
            throw new InvalidTemplateContentException("'" + field + "' must not be blank");
        }
        return text;
    }

    private static void rejectUnknownFields(Map<String, Object> content) {
        Set<String> unknown = new LinkedHashSet<>(content.keySet());
        unknown.removeAll(ALLOWED_FIELDS);
        if (!unknown.isEmpty()) {
            throw new InvalidTemplateContentException("Unknown email content field(s): "
                    + String.join(", ", unknown) + ". Allowed: " + SUBJECT + ", " + HTML_BODY + ", " + TEXT_BODY);
        }
    }

    // Names the field in a syntax error, so the author knows which text to fix.
    private ParsedText parse(String field, String text) {
        try {
            return engine.parse(text);
        } catch (TemplateSyntaxException e) {
            throw new TemplateSyntaxException("In '" + field + "': " + e.getMessage());
        }
    }
}
