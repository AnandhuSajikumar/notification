package com.nodev.notification.config;

import com.nodev.notification.bl.service.CredentialCipher;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Creates the one CredentialCipher bean. A missing environment variable, a key that is not valid
 * Base64 or not 32 bytes, or a current-key-version without a key all stop the application at
 * startup with a clear message, instead of failing on the first gateway save or send.
 */
@Configuration
@EnableConfigurationProperties(CryptoProperties.class)
public class CryptoConfig {

    @Bean
    public CredentialCipher credentialCipher(CryptoProperties properties) {
        return new CredentialCipher(properties.currentKeyVersion(), properties.keys());
    }
}
