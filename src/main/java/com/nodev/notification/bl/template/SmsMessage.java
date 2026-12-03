package com.nodev.notification.bl.template;

/**
 * A finished SMS: the text, plus the DLT template id when the template has one (#46).
 * The DLT entity id and the sender id are not part of the message: they come from the
 * tenant's gateway settings.
 */
public record SmsMessage(String text, String dltTemplateId) implements BuiltMessage {

    public SmsMessage {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("An SMS needs text");
        }
    }

    // The default toString would print the text. For types like OTP it is a secret, so it
    // must never reach a log line by accident.
    @Override
    public String toString() {
        return "SmsMessage[length=" + text.length() + ", dltTemplateId=" + dltTemplateId + "]";
    }
}
