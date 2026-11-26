package com.nodev.notification.bl.service;

import com.nodev.notification.bl.entity.ApiKey;
import com.nodev.notification.bl.entity.Tenant;
import com.nodev.notification.bl.entity.enums.TenantStatus;
import com.nodev.notification.bl.repository.ApiKeyRepository;
import com.nodev.notification.exceptionHandler.InvalidApiKeyException;
import com.nodev.notification.exceptionHandler.TenantSuspendedException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;

@RequiredArgsConstructor
@Slf4j
@Service
public class ApiKeyAuthService {
    private final ApiKeyHasher apiKeyHasher;
    private final ApiKeyRepository apiKeyRepository;

    private static final Duration LAST_USED_REFRESH_INTERVAL = Duration.ofMinutes(5);

    public Long authenticate(String rawKey){
        String keyHash = apiKeyHasher.hash(rawKey);

        ApiKey apiKey = apiKeyRepository.findWithTenantByKeyHash(keyHash)
                .orElseThrow( () -> {
                    log.warn("Rejected request: unknown API key");
                    return new InvalidApiKeyException();
                });

        if(apiKey.isRevoked()){
            log.warn("Rejected request: revoked API key id={} prefix={}", apiKey.getId(), apiKey.getKeyPrefix());
            throw new InvalidApiKeyException();
        }

        Tenant tenant = apiKey.getTenant();
        if (tenant.getStatus() != TenantStatus.ACTIVE) {
            log.warn("Rejected request: tenant {} is not active", tenant.getId());
            throw new TenantSuspendedException(tenant.getId());
        }

        recordUse(apiKey);

        return tenant.getId();
    }

    private void recordUse(ApiKey apiKey) {
        Instant now = Instant.now();
        try {
            apiKeyRepository.touchLastUsed(apiKey.getId(), now, now.minus(LAST_USED_REFRESH_INTERVAL));
        } catch (DataAccessException e) {
            log.warn("Could not record last-used time for API key id={}", apiKey.getId(), e);
        }
    }


}
