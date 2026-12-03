package com.nodev.notification.model;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * Body of PUT /subscribers/{recipientId}. Every field is optional, but one that IS supplied
 * must not be blank: under merge semantics (#32) a blank would count as "supplied" and
 * overwrite a saved value. Same rules as the recipient in a send request.
 */
@Getter
@Setter
public class UpsertSubscriberRequest {

    @Email(message = "email must be a valid email address")
    @Size(max = 255, message = "email must be at most 255 characters")
    @Pattern(regexp = ".*\\S.*", message = "email must not be blank")
    private String email;

    @Size(max = 32, message = "phone must be at most 32 characters")
    @Pattern(regexp = ".*\\S.*", message = "phone must not be blank")
    private String phone;

    @Size(max = 255, message = "pushToken must be at most 255 characters")
    @Pattern(regexp = ".*\\S.*", message = "pushToken must not be blank")
    private String pushToken;
}
