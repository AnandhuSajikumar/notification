package com.nodev.notification.bl.service;

import com.nodev.notification.bl.entity.enums.Channel;
import org.springframework.stereotype.Component;


public record ContactDetails(String email, String phone, String pushToken) {

    public String addressFor(Channel channel){
         return switch (channel){
             case EMAIL -> email;
             case WHATSAPP, SMS -> phone;
             case PUSH -> pushToken;
         };
    }

    @Override
    public String toString() {
        return "ContactDetails[email=" + (email != null) + ", phone=" + (phone != null)
                + ", pushToken=" + (pushToken != null) + "]";
    }
}
