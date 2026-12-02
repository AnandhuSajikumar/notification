package com.nodev.notification.bl.template;

public record EmailMessage(String subject, String htmlBody, String textBody)
        implements BuiltMessage {

    public EmailMessage {
        if (subject == null || subject.isBlank()) {
            throw new IllegalArgumentException("An email needs a subject");
        }
        if (htmlBody == null && textBody == null) {
            throw new IllegalArgumentException("An email needs an HTML body, a text body, or both");
        }
    }

    @Override
    public String toString() {
        return "EmailMessage[subjectLength=" + subject.length()
                + ", html=" + (htmlBody != null)
                + ", text=" + (textBody != null) + "]";
    }
}
