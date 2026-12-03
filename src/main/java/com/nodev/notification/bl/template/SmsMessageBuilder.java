package com.nodev.notification.bl.template;

import com.nodev.notification.bl.entity.enums.Channel;
import com.nodev.notification.exceptionHandler.InvalidTemplateContentException;
import com.nodev.notification.exceptionHandler.MessageTooLongException;
import com.nodev.notification.exceptionHandler.TemplateSyntaxException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Builds SMS messages (#46). Content shape:
 *   text           required, text
 *   dltTemplateId  optional, text (India: the id of the registered DLT template)
 * Any other field is rejected. No escaping: an SMS is plain text (#40).
 *
 * The builder cannot check that the rendered text matches the registered DLT template -
 * that match happens at the carrier, so a mismatch surfaces as a provider rejection at
 * send time. The DLT entity id and sender id live in the gateway settings, not here.
 */
@Component
public class SmsMessageBuilder implements MessageBuilder<SmsMessage> {

    static final String TEXT = "text";
    static final String DLT_TEMPLATE_ID = "dltTemplateId";

    private static final Set<String> ALLOWED_FIELDS = Set.of(TEXT, DLT_TEMPLATE_ID);
    private static final int MAX_DLT_TEMPLATE_ID_LENGTH = 64;

    private final TemplateEngine engine;
    private final int maxLength;

    // Length is counted in Java characters (UTF-16 code units), so an emoji counts as 2. It is a
    // safety cap, not a billing calculation: SMS segments are deliberately not counted.
    public SmsMessageBuilder(TemplateEngine engine,
                             @Value("${notification.sms.max-length:1000}") int maxLength) {
        this.engine = engine;
        this.maxLength = maxLength;
    }

    @Override
    public Channel channel() {
        return Channel.SMS;
    }

    @Override
    public Set<String> validate(Map<String, Object> content) {
        if (content == null || content.isEmpty()) {
            throw new InvalidTemplateContentException("SMS content must not be empty");
        }
        rejectUnknownFields(content);

        String text = optionalText(content, TEXT);
        if (text == null) {
            throw new InvalidTemplateContentException("SMS content needs a '" + TEXT + "'");
        }

        String dltTemplateId = optionalText(content, DLT_TEMPLATE_ID);
        if (dltTemplateId != null && dltTemplateId.length() > MAX_DLT_TEMPLATE_ID_LENGTH) {
            throw new InvalidTemplateContentException(
                    "'" + DLT_TEMPLATE_ID + "' must be at most " + MAX_DLT_TEMPLATE_ID_LENGTH + " characters");
        }

        // dltTemplateId is a plain identifier, not template text: it has no placeholders.
        return new LinkedHashSet<>(parse(text).placeholders());
    }

    @Override
    public SmsMessage build(Map<String, Object> content, Map<String, Object> variables) {
        String text = parse(optionalText(content, TEXT)).render(variables);

        if (text.length() > maxLength) {
            throw new MessageTooLongException(text.length(), maxLength);
        }

        return new SmsMessage(text, optionalText(content, DLT_TEMPLATE_ID));
    }

    // Returns the field's text, or null if it is absent. A present field must be non-blank text.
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
            throw new InvalidTemplateContentException("Unknown SMS content field(s): "
                    + String.join(", ", unknown) + ". Allowed: " + TEXT + ", " + DLT_TEMPLATE_ID);
        }
    }

    private ParsedText parse(String text) {
        try {
            return engine.parse(text);
        } catch (TemplateSyntaxException e) {
            throw new TemplateSyntaxException("In '" + TEXT + "': " + e.getMessage());
        }
    }
}
