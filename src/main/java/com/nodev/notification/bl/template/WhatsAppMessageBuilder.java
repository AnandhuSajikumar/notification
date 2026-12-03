package com.nodev.notification.bl.template;

import com.nodev.notification.bl.entity.enums.Channel;
import com.nodev.notification.exceptionHandler.InvalidTemplateContentException;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Builds WhatsApp template sends (#44, #47). Unlike email and SMS, the wording is not ours:
 * it lives in a template already approved at the provider, so this builder does not use the
 * template engine to produce text. Content shape:
 *   templateRef  required, text  - opaque; only meaningful to the tenant's current WhatsApp
 *                                  provider (switching providers = publish a new version)
 *   language     optional, text
 *   slots        optional, list of variable names; slots.get(0) fills slot 1, and so on.
 *                Each slot names exactly one variable (no composing text from several).
 *
 * Whether the provider has approved the template is NOT checked here: that needs a call with
 * the tenant's credentials, so a rejection surfaces at send time as a permanent failure.
 */
@Component
public class WhatsAppMessageBuilder implements MessageBuilder<WhatsAppMessage> {

    static final String TEMPLATE_REF = "templateRef";
    static final String LANGUAGE = "language";
    static final String SLOTS = "slots";

    private static final Set<String> ALLOWED_FIELDS = Set.of(TEMPLATE_REF, LANGUAGE, SLOTS);
    private static final int MAX_TEMPLATE_REF_LENGTH = 128;
    private static final int MAX_LANGUAGE_LENGTH = 16;

    @Override
    public Channel channel() {
        return Channel.WHATSAPP;
    }

    @Override
    public Set<String> validate(Map<String, Object> content) {
        if (content == null || content.isEmpty()) {
            throw new InvalidTemplateContentException("WhatsApp content must not be empty");
        }
        rejectUnknownFields(content);

        String templateRef = optionalText(content, TEMPLATE_REF);
        if (templateRef == null) {
            throw new InvalidTemplateContentException("WhatsApp content needs a '" + TEMPLATE_REF + "'");
        }
        requireMaxLength(TEMPLATE_REF, templateRef, MAX_TEMPLATE_REF_LENGTH);

        String language = optionalText(content, LANGUAGE);
        if (language != null) {
            requireMaxLength(LANGUAGE, language, MAX_LANGUAGE_LENGTH);
        }

        // The required placeholders are the variables the slots use. A variable used in two
        // slots is one placeholder.
        return new LinkedHashSet<>(readSlots(content));
    }

    @Override
    public WhatsAppMessage build(Map<String, Object> content, Map<String, Object> variables) {
        List<String> slots = readSlots(content);

        // The same shared check the API door uses: every slot's variable present, non-blank and of a supported type.
        TemplateVariables.validate(new LinkedHashSet<>(slots), variables);

        List<String> values = slots.stream()
                .map(name -> TemplateVariables.toText(variables.get(name)))
                .toList();

        return new WhatsAppMessage(optionalText(content, TEMPLATE_REF), optionalText(content, LANGUAGE), values);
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
            throw new InvalidTemplateContentException("Unknown WhatsApp content field(s): "
                    + String.join(", ", unknown) + ". Allowed: " + TEMPLATE_REF + ", " + LANGUAGE + ", " + SLOTS);
        }
    }

    // Slot order is the list order, which guarantees slots run 1, 2, 3 without gaps (what
    // WhatsApp requires). Messages number slots from 1, as WhatsApp does.
    private static List<String> readSlots(Map<String, Object> content) {
        Object raw = content.get(SLOTS);
        if (raw == null) {
            return List.of();
        }
        if (!(raw instanceof List<?> items)) {
            throw new InvalidTemplateContentException("'" + SLOTS + "' must be a list of variable names");
        }

        List<String> names = new ArrayList<>(items.size());
        for (int index = 0; index < items.size(); index++) {
            int slotNumber = index + 1;
            if (!(items.get(index) instanceof String name)) {
                throw new InvalidTemplateContentException(
                        "Slot " + slotNumber + " must be a variable name (text)");
            }
            if (!TemplateEngine.isValidName(name)) {
                throw new InvalidTemplateContentException("Slot " + slotNumber + " has an invalid variable name '"
                        + name + "': use letters, digits and underscores, starting with a letter or underscore");
            }
            names.add(name);
        }
        return names;
    }

    private static void requireMaxLength(String field, String value, int maxLength) {
        if (value.length() > maxLength) {
            throw new InvalidTemplateContentException(
                    "'" + field + "' must be at most " + maxLength + " characters");
        }
    }
}
