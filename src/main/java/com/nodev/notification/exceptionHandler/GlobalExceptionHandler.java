package com.nodev.notification.exceptionHandler;

import com.nodev.notification.model.GenericResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.stream.Collectors;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    // Kept for now: replaced by RequestInProgressException (#37). Remove together
    // with the class once nothing throws it any more.
    @ExceptionHandler(DuplicateNotificationException.class)
    public ResponseEntity<GenericResponse<Void>> handleDuplicate(DuplicateNotificationException e) {
        return ResponseEntity
                .status(HttpStatus.CONFLICT)
                .body(GenericResponse.failure(e.getMessage()));
    }

    // First request with this key is still being processed (#37).
    @ExceptionHandler(RequestInProgressException.class)
    public ResponseEntity<GenericResponse<Void>> handleRequestInProgress(RequestInProgressException e) {
        return ResponseEntity
                .status(HttpStatus.CONFLICT)
                .body(GenericResponse.failure(e.getMessage()));
    }

    // Same idempotency key, different request (#37).
    @ExceptionHandler(IdempotencyKeyReuseException.class)
    public ResponseEntity<GenericResponse<Void>> handleIdempotencyKeyReuse(IdempotencyKeyReuseException e) {
        return ResponseEntity
                .status(HttpStatus.UNPROCESSABLE_ENTITY)
                .body(GenericResponse.failure(e.getMessage()));
    }

    // Unknown or archived template key (#13).
    @ExceptionHandler(TemplateNotFoundException.class)
    public ResponseEntity<GenericResponse<Void>> handleTemplateNotFound(TemplateNotFoundException e) {
        return ResponseEntity
                .status(HttpStatus.NOT_FOUND)
                .body(GenericResponse.failure(e.getMessage()));
    }

    // Missing, blank or unsupported-type placeholder values (#13, #40). The message names
    // every problem at once.
    @ExceptionHandler(InvalidVariablesException.class)
    public ResponseEntity<GenericResponse<Void>> handleInvalidVariables(InvalidVariablesException e) {
        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(GenericResponse.failure(e.getMessage()));
    }

    // A malformed template, found when a version is published (#14). The tenant wrote it.
    @ExceptionHandler(TemplateSyntaxException.class)
    public ResponseEntity<GenericResponse<Void>> handleTemplateSyntax(TemplateSyntaxException e) {
        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(GenericResponse.failure(e.getMessage()));
    }

    // No way to reach the recipient on the template's channel (#35, #36).
    @ExceptionHandler(RecipientUnreachableException.class)
    public ResponseEntity<GenericResponse<Void>> handleRecipientUnreachable(RecipientUnreachableException e) {
        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(GenericResponse.failure(e.getMessage()));
    }

    // Missing, malformed, unknown or revoked API key. A 401 should tell the client which
    // authentication scheme to use, hence the WWW-Authenticate header.
    @ExceptionHandler(InvalidApiKeyException.class)
    public ResponseEntity<GenericResponse<Void>> handleInvalidApiKey(InvalidApiKeyException e) {
        return ResponseEntity
                .status(HttpStatus.UNAUTHORIZED)
                .header(HttpHeaders.WWW_AUTHENTICATE, "Bearer")
                .body(GenericResponse.failure(e.getMessage()));
    }

    // The body could not be read: broken JSON, a wrong type, or an unknown enum value such as an
    // invalid channel or template type. The client's mistake, so 400 - not the 500 catch-all.
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<GenericResponse<Void>> handleUnreadableBody(HttpMessageNotReadableException e) {
        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(GenericResponse.failure("Request body is malformed or contains an invalid value"));
    }

    // Template management errors (#14, #21 - #25, #44).
    @ExceptionHandler(TemplateKeyTakenException.class)
    public ResponseEntity<GenericResponse<Void>> handleTemplateKeyTaken(TemplateKeyTakenException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(GenericResponse.failure(e.getMessage()));
    }

    @ExceptionHandler(InvalidTemplateStateException.class)
    public ResponseEntity<GenericResponse<Void>> handleInvalidTemplateState(InvalidTemplateStateException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(GenericResponse.failure(e.getMessage()));
    }

    @ExceptionHandler(TemplateVersionNotFoundException.class)
    public ResponseEntity<GenericResponse<Void>> handleTemplateVersionNotFound(TemplateVersionNotFoundException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(GenericResponse.failure(e.getMessage()));
    }

    @ExceptionHandler({UnsupportedChannelException.class, InvalidTemplateContentException.class})
    public ResponseEntity<GenericResponse<Void>> handleInvalidTemplateRequest(RuntimeException e) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(GenericResponse.failure(e.getMessage()));
    }

    // The tenant exists but is not active (suspended).
    @ExceptionHandler(TenantSuspendedException.class)
    public ResponseEntity<GenericResponse<Void>> handleTenantSuspended(TenantSuspendedException e) {
        return ResponseEntity
                .status(HttpStatus.FORBIDDEN)
                .body(GenericResponse.failure(e.getMessage()));
    }

    @ExceptionHandler(NotificationNotFoundException.class)
    public ResponseEntity<GenericResponse<Void>> handleNotFound(NotificationNotFoundException e) {
        return ResponseEntity
                .status(HttpStatus.NOT_FOUND)
                .body(GenericResponse.failure(e.getMessage()));
    }

    @ExceptionHandler(InvalidReplayStateException.class)
    public ResponseEntity<GenericResponse<Void>> handleInvalidReplayState(InvalidReplayStateException e) {
        return ResponseEntity
                .status(HttpStatus.CONFLICT)
                .body(GenericResponse.failure(e.getMessage()));
    }

    @ExceptionHandler(RateLimitExceededException.class)
    public ResponseEntity<GenericResponse<Void>> handleRateLimitExceeded(RateLimitExceededException e) {
        return ResponseEntity
                .status(HttpStatus.TOO_MANY_REQUESTS)
                .body(GenericResponse.failure(e.getMessage()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<GenericResponse<Void>> handleValidation(MethodArgumentNotValidException e) {
        String message = e.getBindingResult().getFieldErrors().stream()
                .map(fieldError -> fieldError.getField() + ": " + fieldError.getDefaultMessage())
                .collect(Collectors.joining("; "));
        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(GenericResponse.failure(message));
    }

    // Gateway management errors (#18 - #20). Adapter problem sentences name fields and never
    // include values, so the message is safe to return.
    @ExceptionHandler({UnknownProviderException.class, InvalidGatewayConfigException.class})
    public ResponseEntity<GenericResponse<Void>> handleInvalidGatewayRequest(RuntimeException e) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(GenericResponse.failure(e.getMessage()));
    }

    @ExceptionHandler(GatewayNotFoundException.class)
    public ResponseEntity<GenericResponse<Void>> handleGatewayNotFound(GatewayNotFoundException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(GenericResponse.failure(e.getMessage()));
    }

    @ExceptionHandler({InvalidGatewayStateException.class, DefaultGatewayConflictException.class,
            GatewayModifiedConcurrentlyException.class})
    public ResponseEntity<GenericResponse<Void>> handleGatewayConflict(RuntimeException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(GenericResponse.failure(e.getMessage()));
    }

    // Backstop only. TenantNotSetException lands here on purpose: it is a programming
    // error, so it must surface as a loud internal error, never a friendly 4xx.
    // CredentialCipherException lands here on purpose too: a credential that cannot be
    // encrypted or decrypted is an internal data or configuration problem, not something
    // the caller did, and its message is generic so nothing about the credentials leaks.
    // (On the delivery path the sender catches it and records a PermanentFailure instead.)
    @ExceptionHandler(Exception.class)
    public ResponseEntity<GenericResponse<Void>> handleUnexpected(Exception e) {
        log.error("Unhandled exception", e);
        return ResponseEntity
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(GenericResponse.failure("Something went wrong. Please try again."));
    }
}
