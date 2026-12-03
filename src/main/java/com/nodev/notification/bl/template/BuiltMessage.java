package com.nodev.notification.bl.template;

public  sealed  interface BuiltMessage permits EmailMessage, SmsMessage, WhatsAppMessage {
}
