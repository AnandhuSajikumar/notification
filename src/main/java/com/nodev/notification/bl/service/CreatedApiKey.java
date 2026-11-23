package com.nodev.notification.bl.service;

import org.springframework.stereotype.Component;

import java.time.Instant;


public record CreatedApiKey(Long id, String key, String prefix, String label, Instant createdAt) {

    @Override
    public String toString() {
        return "CreatedApiKey[id=" + id + ", prefix=" + prefix + ", label=" + label + "]";
    }
}
