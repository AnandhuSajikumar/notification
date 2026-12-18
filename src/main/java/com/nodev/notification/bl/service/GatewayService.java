package com.nodev.notification.bl.service;

import com.nodev.notification.bl.entity.Gateway;
import com.nodev.notification.bl.entity.Tenant;
import com.nodev.notification.bl.entity.enums.Channel;
import com.nodev.notification.bl.entity.enums.GatewayStatus;
import com.nodev.notification.bl.entity.enums.TenantStatus;
import com.nodev.notification.bl.repository.GatewayRepository;
import com.nodev.notification.bl.repository.TenantRepository;
import com.nodev.notification.bl.sender.ProviderAdapter;
import com.nodev.notification.bl.sender.ProviderCatalog;
import com.nodev.notification.exceptionHandler.DefaultGatewayConflictException;
import com.nodev.notification.exceptionHandler.GatewayModifiedConcurrentlyException;
import com.nodev.notification.exceptionHandler.GatewayNotFoundException;
import com.nodev.notification.exceptionHandler.InvalidGatewayConfigException;
import com.nodev.notification.exceptionHandler.InvalidGatewayStateException;
import com.nodev.notification.exceptionHandler.TenantNotFoundException;
import com.nodev.notification.exceptionHandler.TenantSuspendedException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A tenant's gateways (#2, #18 - #20). The tenant is always an explicit parameter (#38), and
 * every lookup includes it, so another tenant's gateway is simply "not found".
 *
 * Rules (decisions, in short):
 *  - medium and provider type are fixed after creation; to switch provider, create a new gateway,
 *    make it the default, and disable the old one. Gateways are disabled, never deleted;
 *  - the first gateway for a medium (no default exists yet) becomes the default automatically;
 *  - settings and credentials are replaced SEPARATELY and whole (no merge). Each replacement is
 *    validated by the provider's adapter as a full pair: a settings update decrypts the stored
 *    credentials just to validate them, a credentials update validates against the stored settings
 *    and decrypts nothing. Stored ciphertext is untouched when only settings change;
 *  - optimistic locking (V19) rejects a change made from a stale copy.
 *
 * No network I/O in here: validation is local and credentials are only decrypted in memory.
 * Credentials and settings are never logged, and no method returns plain credentials.
 *
 * Every write flushes INSIDE its try block (saveAndFlush): a conflict is raised by the flush, and
 * would otherwise escape at commit, after the try, as a raw 500.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class GatewayService {

    private static final int MAX_LABEL_LENGTH = 64;   // matches the label column

    private final GatewayRepository gatewayRepository;
    private final TenantRepository tenantRepository;
    private final ProviderCatalog providerCatalog;
    private final CredentialCipher credentialCipher;

    @Transactional
    public Gateway create(Long tenantId, Channel medium, String providerType, String label,
                          Map<String, Object> settings, Map<String, String> credentials) {
        Objects.requireNonNull(tenantId, "tenantId must not be null");
        Objects.requireNonNull(medium, "medium must not be null");

        // Unknown provider for this medium: 400, before anything else is looked at.
        ProviderAdapter<?> adapter = providerCatalog.require(medium, providerType);

        // Label and provider problems are reported together.
        List<String> problems = new ArrayList<>();
        String cleanLabel = checkLabel(label, problems);
        Map<String, Object> cleanSettings = settings == null ? new LinkedHashMap<>() : new LinkedHashMap<>(settings);
        Map<String, String> cleanCredentials = credentials == null ? Map.of() : Map.copyOf(credentials);
        problems.addAll(adapter.validate(cleanSettings, cleanCredentials));
        throwIfAny(problems);

        Tenant tenant = tenantRepository.findById(tenantId)
                .orElseThrow(() -> new TenantNotFoundException(tenantId));
        if (tenant.getStatus() != TenantStatus.ACTIVE) {
            throw new TenantSuspendedException(tenantId);
        }

        EncryptedCredentials encrypted = credentialCipher.encrypt(tenantId, cleanCredentials);
        Gateway gateway = new Gateway(tenant, medium, providerType, cleanLabel, cleanSettings,
                encrypted.ciphertext(), encrypted.keyVersion());

        // The first gateway for the medium becomes the default (decision).
        if (gatewayRepository.findDefaultActive(tenantId, medium).isEmpty()) {
            gateway.markDefault();
        }

        try {
            gateway = gatewayRepository.saveAndFlush(gateway);
        } catch (DataIntegrityViolationException e) {
            // The only constraint that can fire here is the one-default-per-medium index: a
            // parallel create for the same tenant and medium won. Anything else is a real error.
            if (!gateway.isDefault()) {
                throw e;
            }
            log.warn("Default gateway conflict on create: tenantId={} medium={}", tenantId, medium);
            throw new DefaultGatewayConflictException(medium);
        }

        log.info("Created gateway id={} tenantId={} medium={} providerType={} default={}",
                gateway.getId(), tenantId, medium, providerType, gateway.isDefault());
        return gateway;
    }

    @Transactional(readOnly = true)
    public Gateway get(Long tenantId, Long gatewayId) {
        return require(tenantId, gatewayId);
    }

    @Transactional(readOnly = true)
    public List<Gateway> list(Long tenantId) {
        return gatewayRepository.findByTenant_IdOrderByIdAsc(tenantId);
    }

    /** Replaces the whole settings set. Validated against the stored credentials as a pair. */
    @Transactional
    public Gateway replaceSettings(Long tenantId, Long gatewayId, Map<String, Object> newSettings) {
        Gateway gateway = require(tenantId, gatewayId);
        ProviderAdapter<?> adapter = providerCatalog.require(gateway.getMedium(), gateway.getProviderType());

        Map<String, Object> cleanSettings = newSettings == null ? new LinkedHashMap<>() : new LinkedHashMap<>(newSettings);

        // Decrypted only to be validated, kept in this method, never logged or returned. A stored value
        // that cannot be decrypted throws CredentialCipherException (the 500 backstop): replacing the
        // credentials still works, because that path decrypts nothing.
        Map<String, String> storedCredentials = credentialCipher.decrypt(
                tenantId, gateway.getCredentialsEncrypted(), gateway.getEncryptionKeyVersion());

        throwIfAny(adapter.validate(cleanSettings, storedCredentials));

        gateway.updateSettings(cleanSettings);
        gateway = saveOrConflict(gateway);

        log.info("Replaced settings of gateway id={} tenantId={}", gatewayId, tenantId);
        return gateway;
    }

    /** Replaces the whole credentials set. Validated against the stored settings; nothing is decrypted. */
    @Transactional
    public Gateway replaceCredentials(Long tenantId, Long gatewayId, Map<String, String> newCredentials) {
        Gateway gateway = require(tenantId, gatewayId);
        ProviderAdapter<?> adapter = providerCatalog.require(gateway.getMedium(), gateway.getProviderType());

        Map<String, String> cleanCredentials = newCredentials == null ? Map.of() : Map.copyOf(newCredentials);

        throwIfAny(adapter.validate(gateway.getSettings(), cleanCredentials));

        // Encrypted with the CURRENT key version, so replacing credentials also moves a row onto the newest key.
        EncryptedCredentials encrypted = credentialCipher.encrypt(tenantId, cleanCredentials);
        gateway.replaceCredentials(encrypted.ciphertext(), encrypted.keyVersion());
        gateway = saveOrConflict(gateway);

        log.info("Replaced credentials of gateway id={} tenantId={}", gatewayId, tenantId);
        return gateway;
    }

    /**
     * Makes this gateway the tenant's default for its medium. A disabled gateway cannot be the
     * default. Already the default: nothing to do. Otherwise the old default is cleared AND flushed
     * first (the one-default index is checked per statement), then this one is set.
     */
    @Transactional
    public Gateway setDefault(Long tenantId, Long gatewayId) {
        Gateway gateway = require(tenantId, gatewayId);

        if (gateway.getStatus() != GatewayStatus.ACTIVE) {
            throw new InvalidGatewayStateException(
                    "A disabled gateway cannot be the default. Enable it first.");
        }
        if (gateway.isDefault()) {
            return gateway;
        }

        try {
            gatewayRepository.findDefaultActive(tenantId, gateway.getMedium()).ifPresent(current -> {
                current.clearDefault();
                gatewayRepository.saveAndFlush(current);
            });
            gateway.markDefault();
            gateway = gatewayRepository.saveAndFlush(gateway);
        } catch (OptimisticLockingFailureException | DataIntegrityViolationException e) {
            // A parallel switch won: it changed the old default first, or took the default slot first.
            log.warn("Default gateway conflict on switch: tenantId={} medium={} gatewayId={}",
                    tenantId, gateway.getMedium(), gatewayId);
            throw new DefaultGatewayConflictException(gateway.getMedium());
        }

        log.info("Gateway id={} is now the default for tenantId={} medium={}",
                gatewayId, tenantId, gateway.getMedium());
        return gateway;
    }

    /**
     * Disables a gateway (never deleted: delivery attempts reference it, #20). A default gateway also
     * loses its default flag, because the index only counts ACTIVE defaults: the tenant then has no
     * default for the medium until it sets one, and sends fail permanently with "no default gateway".
     */
    @Transactional
    public Gateway disable(Long tenantId, Long gatewayId) {
        Gateway gateway = require(tenantId, gatewayId);

        if (gateway.getStatus() == GatewayStatus.DISABLED) {
            return gateway;
        }
        gateway.disable();
        gateway.clearDefault();
        gateway = saveOrConflict(gateway);

        log.info("Disabled gateway id={} tenantId={}", gatewayId, tenantId);
        return gateway;
    }

    /** Enables a gateway. It does NOT become the default: that stays an explicit step. */
    @Transactional
    public Gateway enable(Long tenantId, Long gatewayId) {
        Gateway gateway = require(tenantId, gatewayId);

        if (gateway.getStatus() == GatewayStatus.ACTIVE) {
            return gateway;
        }
        gateway.enable();
        gateway = saveOrConflict(gateway);

        log.info("Enabled gateway id={} tenantId={}", gatewayId, tenantId);
        return gateway;
    }

    private Gateway require(Long tenantId, Long gatewayId) {
        Objects.requireNonNull(tenantId, "tenantId must not be null");
        Objects.requireNonNull(gatewayId, "gatewayId must not be null");
        return gatewayRepository.findByIdAndTenant_Id(gatewayId, tenantId)
                .orElseThrow(() -> new GatewayNotFoundException(gatewayId));
    }

    // Flush inside the try: an optimistic-lock failure is raised by the flush, not by the
    // method returning. A stale copy is rejected instead of overwriting a newer change.
    private Gateway saveOrConflict(Gateway gateway) {
        try {
            return gatewayRepository.saveAndFlush(gateway);
        } catch (OptimisticLockingFailureException e) {
            log.warn("Gateway id={} was modified concurrently", gateway.getId());
            throw new GatewayModifiedConcurrentlyException(gateway.getId());
        }
    }

    // The label arrives from a user, so the controller will validate it too; this is the
    // service's own guard. Problems are collected, not thrown, so they are reported with the
    // provider's problems in one answer.
    private static String checkLabel(String label, List<String> problems) {
        if (label == null || label.isBlank()) {
            problems.add("label must not be blank");
            return null;
        }
        String trimmed = label.strip();
        if (trimmed.length() > MAX_LABEL_LENGTH) {
            problems.add("label must be at most " + MAX_LABEL_LENGTH + " characters");
        }
        return trimmed;
    }

    private static void throwIfAny(List<String> problems) {
        if (!problems.isEmpty()) {
            throw new InvalidGatewayConfigException(problems);
        }
    }
}
