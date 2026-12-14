package com.nodev.notification.config;

import com.nodev.notification.bl.service.CredentialCipher;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.util.Arrays;
import java.util.Base64;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Proves the wiring from properties works and that bad configuration stops the application at
 * startup. ApplicationContextRunner starts only the configuration under test: no database, no Kafka.
 */
class CryptoConfigTest {

    private static final String KEY = key(1);

    private final ApplicationContextRunner runner =
            new ApplicationContextRunner().withUserConfiguration(CryptoConfig.class);

    private static String key(int fill) {
        byte[] bytes = new byte[32];
        Arrays.fill(bytes, (byte) fill);
        return Base64.getEncoder().encodeToString(bytes);
    }

    @Test
    void createsTheCipherFromProperties() {
        runner.withPropertyValues(
                        "notification.crypto.current-key-version=1",
                        "notification.crypto.keys.1=" + KEY)
                .run(context -> {
                    assertThat(context).hasSingleBean(CredentialCipher.class);
                    var encrypted = context.getBean(CredentialCipher.class).encrypt(1L, Map.of("a", "b"));
                    assertThat(encrypted.keyVersion()).isEqualTo(1);
                });
    }

    @Test
    void supportsSeveralKeyVersionsForRotation() {
        runner.withPropertyValues(
                        "notification.crypto.current-key-version=2",
                        "notification.crypto.keys.1=" + KEY,
                        "notification.crypto.keys.2=" + key(2))
                .run(context -> {
                    var encrypted = context.getBean(CredentialCipher.class).encrypt(1L, Map.of("a", "b"));
                    assertThat(encrypted.keyVersion()).isEqualTo(2);
                });
    }

    @Test
    void refusesToStart_whenThereAreNoKeys() {
        runner.withPropertyValues("notification.crypto.current-key-version=1")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void refusesToStart_whenTheCurrentVersionHasNoKey() {
        runner.withPropertyValues(
                        "notification.crypto.current-key-version=2",
                        "notification.crypto.keys.1=" + KEY)
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void refusesToStart_whenAKeyIsTheWrongSize() {
        runner.withPropertyValues(
                        "notification.crypto.current-key-version=1",
                        "notification.crypto.keys.1=" + Base64.getEncoder().encodeToString(new byte[16]))
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void propertiesToString_doesNotPrintTheKeys() {
        var properties = new CryptoProperties(1, Map.of(1, KEY));

        assertThat(properties.toString()).doesNotContain(KEY);
    }
}
