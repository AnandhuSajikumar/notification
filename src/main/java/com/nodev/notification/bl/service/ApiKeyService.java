package com.nodev.notification.bl.service;

import com.nodev.notification.bl.entity.ApiKey;
import com.nodev.notification.bl.entity.Tenant;
import com.nodev.notification.bl.entity.enums.TenantStatus;
import com.nodev.notification.bl.repository.ApiKeyRepository;
import com.nodev.notification.bl.repository.TenantRepository;
import com.nodev.notification.exceptionHandler.TenantNotFoundException;
import com.nodev.notification.exceptionHandler.TenantSuspendedException;
import com.nodev.notification.bl.service.CreatedApiKey;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Issues API keys. Takes the tenant id as a plain parameter (#38) and does not care
 * how the caller proved who they were: the dashboard endpoint will pass the tenant
 * from the logged-in session, tests can pass one directly.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class ApiKeyService {

    private static final int MAX_LABEL_LENGTH = 64;   // matches the label column

    private final TenantRepository tenantRepository;
    private final ApiKeyRepository apiKeyRepository;
    private final ApiKeyGenerator apiKeyGenerator;

    /**
     * Creates a key for the tenant. The raw key is in the returned object and
     * nowhere else: only its hash is stored, so it cannot be retrieved later.
     */
    @Transactional
    public CreatedApiKey createKey(Long tenantId, String label) {
        String cleanLabel = validateLabel(label);

        Tenant tenant = tenantRepository.findById(tenantId)
                .orElseThrow(() -> new TenantNotFoundException(tenantId));

        if (tenant.getStatus() != TenantStatus.ACTIVE) {
            throw new TenantSuspendedException(tenantId);
        }

        GeneratedApiKey generated = apiKeyGenerator.generate();

        ApiKey saved = apiKeyRepository.save(
                new ApiKey(tenant, generated.keyHash(), generated.displayPrefix(), cleanLabel));

        // Never log the raw key: only the id and the display prefix.
        log.info("Created API key id={} tenantId={} prefix={}", saved.getId(), tenantId, saved.getKeyPrefix());

        return new CreatedApiKey(saved.getId(), generated.rawKey(), saved.getKeyPrefix(),
                saved.getLabel(), saved.getCreatedAt());
    }

    // The label arrives from a user, so the controller will also validate it; this is
    // the service's own guard so it is safe to call from anywhere.
    private static String validateLabel(String label) {
        if (label == null || label.isBlank()) {
            throw new IllegalArgumentException("label must not be blank");
        }
        String trimmed = label.trim();
        if (trimmed.length() > MAX_LABEL_LENGTH) {
            throw new IllegalArgumentException("label must be at most " + MAX_LABEL_LENGTH + " characters");
        }
        return trimmed;
    }
}
