package com.nodev.notification.bl.service;

import com.nodev.notification.exceptionHandler.CredentialCipherException;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Base64;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** No Spring, no database: CredentialCipher is a plain class. */
class CredentialCipherTest {

    private static final Long TENANT = 7L;
    private static final Map<String, String> CREDENTIALS =
            Map.of("username", "smtp-user", "password", "s3cret-value");

    // A valid 32-byte key, Base64-encoded. Different fill bytes give different keys.
    private static String key(int fill) {
        byte[] bytes = new byte[32];
        Arrays.fill(bytes, (byte) fill);
        return Base64.getEncoder().encodeToString(bytes);
    }

    private static CredentialCipher cipher() {
        return new CredentialCipher(1, Map.of(1, key(1)));
    }

    @Test
    void encryptThenDecrypt_returnsTheSameCredentials() {
        CredentialCipher cipher = cipher();

        EncryptedCredentials encrypted = cipher.encrypt(TENANT, CREDENTIALS);

        assertThat(cipher.decrypt(TENANT, encrypted.ciphertext(), encrypted.keyVersion()))
                .isEqualTo(CREDENTIALS);
    }

    @Test
    void ciphertextDoesNotContainThePlaintext() {
        EncryptedCredentials encrypted = cipher().encrypt(TENANT, CREDENTIALS);

        assertThat(encrypted.ciphertext()).doesNotContain("s3cret-value").doesNotContain("smtp-user");
    }

    @Test
    void encryptingTheSameInputTwice_givesDifferentCiphertext() {
        CredentialCipher cipher = cipher();

        String first = cipher.encrypt(TENANT, CREDENTIALS).ciphertext();
        String second = cipher.encrypt(TENANT, CREDENTIALS).ciphertext();

        assertThat(first).isNotEqualTo(second);   // a fresh nonce every time
    }

    @Test
    void decryptingForADifferentTenant_fails() {
        CredentialCipher cipher = cipher();
        EncryptedCredentials encrypted = cipher.encrypt(TENANT, CREDENTIALS);

        assertThatThrownBy(() -> cipher.decrypt(8L, encrypted.ciphertext(), encrypted.keyVersion()))
                .isInstanceOf(CredentialCipherException.class)
                .hasMessageNotContaining("s3cret-value");
    }

    @Test
    void anAlteredValue_fails() {
        CredentialCipher cipher = cipher();
        EncryptedCredentials encrypted = cipher.encrypt(TENANT, CREDENTIALS);

        byte[] raw = Base64.getDecoder().decode(encrypted.ciphertext());
        raw[raw.length - 1] ^= 1;   // flip one bit in the tamper seal
        String tampered = Base64.getEncoder().encodeToString(raw);

        assertThatThrownBy(() -> cipher.decrypt(TENANT, tampered, 1))
                .isInstanceOf(CredentialCipherException.class);
    }

    @Test
    void anAlteredNonce_fails() {
        CredentialCipher cipher = cipher();
        EncryptedCredentials encrypted = cipher.encrypt(TENANT, CREDENTIALS);

        byte[] raw = Base64.getDecoder().decode(encrypted.ciphertext());
        raw[0] ^= 1;   // first byte is part of the nonce
        String tampered = Base64.getEncoder().encodeToString(raw);

        assertThatThrownBy(() -> cipher.decrypt(TENANT, tampered, 1))
                .isInstanceOf(CredentialCipherException.class);
    }

    @Test
    void aValueTooShortToHoldANonce_fails() {
        String tooShort = Base64.getEncoder().encodeToString(new byte[5]);

        assertThatThrownBy(() -> cipher().decrypt(TENANT, tooShort, 1))
                .isInstanceOf(CredentialCipherException.class);
    }

    @Test
    void aValueThatIsNotBase64_fails() {
        assertThatThrownBy(() -> cipher().decrypt(TENANT, "not base64 !!", 1))
                .isInstanceOf(CredentialCipherException.class);
    }

    @Test
    void anUnknownKeyVersion_fails() {
        CredentialCipher cipher = cipher();
        EncryptedCredentials encrypted = cipher.encrypt(TENANT, CREDENTIALS);

        assertThatThrownBy(() -> cipher.decrypt(TENANT, encrypted.ciphertext(), 99))
                .isInstanceOf(CredentialCipherException.class);
    }

    @Test
    void afterRotation_oldRowsStillDecrypt_andNewOnesUseTheNewKey() {
        EncryptedCredentials oldRow = cipher().encrypt(TENANT, CREDENTIALS);   // saved under key 1

        CredentialCipher rotated = new CredentialCipher(2, Map.of(1, key(1), 2, key(2)));

        assertThat(rotated.decrypt(TENANT, oldRow.ciphertext(), oldRow.keyVersion())).isEqualTo(CREDENTIALS);
        assertThat(rotated.encrypt(TENANT, CREDENTIALS).keyVersion()).isEqualTo(2);
    }

    @Test
    void decryptingWithTheWrongKeyVersion_fails() {
        EncryptedCredentials oldRow = cipher().encrypt(TENANT, CREDENTIALS);   // saved under key 1
        CredentialCipher rotated = new CredentialCipher(2, Map.of(1, key(1), 2, key(2)));

        assertThatThrownBy(() -> rotated.decrypt(TENANT, oldRow.ciphertext(), 2))   // claims key 2
                .isInstanceOf(CredentialCipherException.class);
    }

    @Test
    void aKeyThatIsNotBase64_isRejectedAtConstruction() {
        assertThatThrownBy(() -> new CredentialCipher(1, Map.of(1, "not base64 !!")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Key version 1");
    }

    @Test
    void aKeyThatIsNot32Bytes_isRejectedAtConstruction() {
        String sixteenBytes = Base64.getEncoder().encodeToString(new byte[16]);

        assertThatThrownBy(() -> new CredentialCipher(1, Map.of(1, sixteenBytes)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("32 bytes");
    }

    @Test
    void aCurrentKeyVersionWithoutAKey_isRejectedAtConstruction() {
        assertThatThrownBy(() -> new CredentialCipher(2, Map.of(1, key(1))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("current key version 2");
    }

    @Test
    void encryptedCredentialsToString_doesNotPrintTheCiphertext() {
        EncryptedCredentials encrypted = cipher().encrypt(TENANT, CREDENTIALS);

        assertThat(encrypted.toString()).doesNotContain(encrypted.ciphertext());
    }
}
