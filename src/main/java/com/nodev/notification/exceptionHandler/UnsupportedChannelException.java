package com.nodev.notification.exceptionHandler;

import com.nodev.notification.bl.entity.enums.Channel;

/** No builder exists for this channel, so a template cannot be created for it (#44). Mapped to 400. */
public class UnsupportedChannelException extends RuntimeException {
    public UnsupportedChannelException(Channel channel) {
        super("Templates for channel " + channel + " are not supported");
    }
}
