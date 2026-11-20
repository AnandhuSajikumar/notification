package com.nodev.notification.model;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.HashMap;
import java.util.Map;

/**
 * Body of POST /notifications (send request contract, #35 / #36).
 *
 * There is deliberately no channel, tenant or template version here: the
 * template key supplies the channel and version, and the API key supplies the
 * tenant (#4).
 *
 * Only shape is validated here. Rules that need the template (is the key known
 * and active, do the variables cover its placeholders, do the recipient
 * details cover its channel) belong to the door checks in the service (#13, #36).
 */
@Getter
@Setter
public class CreateNotificationRequest {

    // Same format the templates table enforces (#21).
    @NotBlank(message = "templateKey is required")
    @Size(max = 64, message = "templateKey must be at most 64 characters")
    @Pattern(regexp = "^[a-z0-9]+(-[a-z0-9]+)*$",
            message = "templateKey may contain only lowercase letters, digits and hyphens")
    private String templateKey;

    @NotNull(message = "recipient is required")
    @Valid
    private Recipient recipient;

    // Optional when the template has no placeholders (#36). Never null to callers.
    private Map<String, Object> variables = new HashMap<>();

    @NotBlank(message = "idempotencyKey is required")
    @Size(max = 128, message = "idempotencyKey must be at most 128 characters")
    private String idempotencyKey;

    // "variables": null in the JSON is treated the same as leaving it out.
    public Map<String, Object> getVariables() {
        return variables == null ? new HashMap<>() : variables;
    }

    /**
     * Either an id, or a contact detail that covers the template's channel, must be
     * present (#35) - that cross-field rule needs the template, so it is checked in
     * the service, not here. Fields that ARE supplied must not be blank, because a
     * blank is "supplied" and would otherwise overwrite a saved value when merged (#32).
     */
    @Getter
    @Setter
    public static class Recipient {

        // Producer-chosen id (optional). The "addr:" prefix is reserved for ids the
        // service derives from an address when no id is sent (#35).
        @Size(max = 64, message = "recipient.id must be at most 64 characters")
        @Pattern(regexp = ".*\\S.*", message = "recipient.id must not be blank")
        @Pattern(regexp = "^(?!addr:).*$", message = "recipient.id must not start with the reserved prefix 'addr:'")
        private String id;

        @Email(message = "recipient.email must be a valid email address")
        @Size(max = 255, message = "recipient.email must be at most 255 characters")
        @Pattern(regexp = ".*\\S.*", message = "recipient.email must not be blank")
        private String email;

        @Size(max = 32, message = "recipient.phone must be at most 32 characters")
        @Pattern(regexp = ".*\\S.*", message = "recipient.phone must not be blank")
        private String phone;

        @Size(max = 255, message = "recipient.pushToken must be at most 255 characters")
        @Pattern(regexp = ".*\\S.*", message = "recipient.pushToken must not be blank")
        private String pushToken;
    }
}
