package com.nodev.notification.bl.template;

import org.hibernate.cache.spi.access.UnknownAccessTypeException;

public enum TemplateType {
    OTP, WELCOME, ALERT, PROMOTIONAL;

    public static TemplateType fromIdentifier(String identifier)
    {
        if(identifier == null){
            throw new UnknownAccessTypeException(identifier);
        }
        try{
            return TemplateType.valueOf(identifier);
        }
        catch(IllegalArgumentException ex){
            throw new UnknownAccessTypeException(identifier);

        }
    }
}

