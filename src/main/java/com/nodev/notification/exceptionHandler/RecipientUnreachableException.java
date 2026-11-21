package com.nodev.notification.exceptionHandler;

import com.nodev.notification.bl.entity.enums.Channel;

/**
 * The request gives no way to reach the recipient on the template's channel (#36):
 * no usable recipient id, and no contact detail matching the channel. Rejected at
 * the door so the producer, who is still waiting, can fix it.
 */
public class RecipientUnreachableException extends RuntimeException {
    public RecipientUnreachableException(Channel channel) {
        super("The recipient must have an id, or a contact detail that covers the template's channel ("
                + channel + ")");
    }
}
