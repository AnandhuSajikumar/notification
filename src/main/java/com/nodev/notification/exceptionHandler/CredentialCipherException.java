package com.nodev.notification.exceptionHandler;

/**
 * Gateway credentials could not be encrypted or decrypted: unknown key version, a value that
 * is malformed or has been altered, a different tenant than the one it was encrypted for, or a
 * crypto failure. Thrown only by CredentialCipher.
 *
 * Internal data/configuration problem, not something a caller did, so it is deliberately NOT
 * mapped to a friendly 4xx: if it ever surfaces through an HTTP path (gateway creation), the
 * 500 backstop is the right answer, same as TenantNotSetException. On the delivery path the
 * sender catches it and records a PermanentFailure, because retrying cannot fix it.
 *
 * The message is generic on purpose: it must never hint at, or contain, credential content.
 */
public class CredentialCipherException extends RuntimeException {

    public CredentialCipherException(String message) {
        super(message);
    }

    // For failures while ENCRYPTING, where the cause cannot contain stored secrets.
    // Decrypt failures are thrown without a cause, deliberately.
    public CredentialCipherException(String message, Throwable cause) {
        super(message, cause);
    }
}
