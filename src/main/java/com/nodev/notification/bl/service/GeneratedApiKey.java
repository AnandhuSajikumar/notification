package com.nodev.notification.bl.service;

public record GeneratedApiKey(String rawKey, String displayPrefix, String keyHash) {

    @Override
    public String toString(){
        return "GeneratedApiKey[prefix=\" + displayPrefix + \"]";
    }
}
