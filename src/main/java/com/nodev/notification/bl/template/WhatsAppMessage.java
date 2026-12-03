package com.nodev.notification.bl.template;

import java.util.List;

public record WhatsAppMessage(String templateRef, String language, List<String> slotValues)
        implements BuiltMessage {

    public WhatsAppMessage {
        if (templateRef == null || templateRef.isBlank()) {
            throw new IllegalArgumentException("A WhatsApp message needs a template reference");
        }
        slotValues = slotValues == null ? List.of() : List.copyOf(slotValues);   // immutable copy
    }

    @Override
    public String toString() {
        return "WhatsAppMessage[templateRef=" + templateRef + ", language=" + language
                + ", slotCount=" + slotValues.size() + "]";
    }
}