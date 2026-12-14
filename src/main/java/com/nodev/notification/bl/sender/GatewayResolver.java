package com.nodev.notification.bl.sender;

import com.nodev.notification.bl.entity.enums.Channel;
import com.nodev.notification.bl.repository.GatewayRepository;
import com.nodev.notification.bl.service.CredentialCipher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Finds a tenant's default ACTIVE gateway for a medium and decrypts its credentials (#1, #2).
 * The one place stored credentials are turned back into usable ones, so senders and adapters
 * never see ciphertext or touch the cipher.
 *
 * Empty means the tenant has no usable gateway for the medium: the caller turns that into a
 * PermanentFailure with a clear reason (#2).
 *
 * Not @Transactional on purpose: the repository call is its own short read, and the decrypt
 * is local computation. Nothing is held open, and the network call happens later in the adapter.
 * A gateway whose credentials cannot be decrypted (wrong key, altered or corrupt value) is a
 * data problem: the exception propagates to the sender's backstop, and is not hidden as "no gateway".
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class GatewayResolver {

    private final GatewayRepository gatewayRepository;
    private final CredentialCipher credentialCipher;

    public Optional<ResolvedGateway> resolve(Long tenantId, Channel medium) {
        return gatewayRepository.findDefaultActive(tenantId, medium)
                .map(gateway -> {
                    var credentials = credentialCipher.decrypt(
                            tenantId, gateway.getCredentialsEncrypted(), gateway.getEncryptionKeyVersion());

                    // Log the id only, never the credentials or settings.
                    log.debug("Resolved gateway id={} for tenantId={} medium={}", gateway.getId(), tenantId, medium);

                    return new ResolvedGateway(
                            gateway.getId(),
                            gateway.getProviderType(),
                            new GatewayConfig(gateway.getSettings(), credentials));
                });
    }
}
