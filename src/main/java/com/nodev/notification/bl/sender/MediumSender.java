package com.nodev.notification.bl.sender;

import com.nodev.notification.bl.entity.enums.Channel;
import com.nodev.notification.bl.template.BuiltMessage;
import com.nodev.notification.exceptionHandler.CredentialCipherException;
import lombok.extern.slf4j.Slf4j;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * The shared flow of every sender (#1): find the tenant's default gateway for the medium, pick the
 * adapter for its provider type, send, and report ONE of the three outcomes (#15). One small
 * subclass per medium only names the message type and the medium.
 *
 * Outcomes:
 *   no default gateway for the medium        PermanentFailure (#2, configuration error)
 *   credentials cannot be decrypted          PermanentFailure (retrying cannot fix it)
 *   no adapter for the gateway's provider    PermanentFailure (data/configuration problem)
 *   adapter returns a result                 passed through unchanged (it classified it)
 *   anything else unexpected (RuntimeException)  TemporaryFailure (decision: retry over drop;
 *                                            accepts a small duplicate risk)
 * Errors (OutOfMemoryError etc.) are NOT caught.
 *
 * Stateless: the only fields are fixed at construction and never change, so one instance is safe
 * to share between threads. Call it with no database transaction open: the adapter does network I/O.
 *
 * The failure reason stored on the attempt is a fixed, generic sentence. It never copies the
 * exception's message, which can echo an address, a token or message content. The full exception
 * goes to the log, which carries tenant, gateway and medium, never the address, message or credentials.
 */
@Slf4j
public abstract class MediumSender<M extends BuiltMessage> {

    private final Channel channel;
    private final GatewayResolver gatewayResolver;
    private final Map<String, ProviderAdapter<M>> adaptersByType;

    protected MediumSender(Channel channel, GatewayResolver gatewayResolver, List<ProviderAdapter<M>> adapters) {
        this.channel = Objects.requireNonNull(channel, "channel must not be null");
        this.gatewayResolver = Objects.requireNonNull(gatewayResolver, "gatewayResolver must not be null");

        Map<String, ProviderAdapter<M>> byType = new HashMap<>();
        for (ProviderAdapter<M> adapter : adapters) {
            if (adapter.channel() != channel) {
                throw new IllegalArgumentException("Adapter '" + adapter.providerType()
                        + "' serves " + adapter.channel() + ", not " + channel);
            }
            if (byType.putIfAbsent(adapter.providerType(), adapter) != null) {
                throw new IllegalArgumentException("Two adapters registered for provider type '"
                        + adapter.providerType() + "' on " + channel);
            }
        }
        this.adaptersByType = Map.copyOf(byType);
    }

    public SendOutcome send(Long tenantId, M message, String address) {
        // Programming errors: fail loudly here, not as a "temporary failure" below.
        Objects.requireNonNull(tenantId, "tenantId must not be null");
        Objects.requireNonNull(message, "message must not be null");
        Objects.requireNonNull(address, "address must not be null");

        Long gatewayId = null;
        try {
            Optional<ResolvedGateway> resolved = gatewayResolver.resolve(tenantId, channel);
            if (resolved.isEmpty()) {
                log.warn("No default gateway: tenantId={} medium={}", tenantId, channel);
                return SendOutcome.withoutGateway(
                        new SendResult.PermanentFailure("No default gateway is configured for " + channel));
            }

            ResolvedGateway gateway = resolved.get();
            gatewayId = gateway.gatewayId();

            ProviderAdapter<M> adapter = adaptersByType.get(gateway.providerType());
            if (adapter == null) {
                log.error("No adapter for provider type: tenantId={} gatewayId={} medium={} providerType={}",
                        tenantId, gatewayId, channel, gateway.providerType());
                return new SendOutcome(
                        new SendResult.PermanentFailure("No adapter exists for provider type '"
                                + gateway.providerType() + "'"),
                        gatewayId);
            }

            SendResult result = adapter.send(message, address, gateway.config());
            if (result == null) {
                // A contract violation by the adapter: a bug, handled by the backstop below.
                throw new IllegalStateException("Adapter '" + adapter.providerType() + "' returned no result");
            }
            return new SendOutcome(result, gatewayId);

        } catch (CredentialCipherException e) {
            // The resolver could not decrypt: no gateway id is known, and a retry cannot fix it.
            log.error("Gateway credentials could not be decrypted: tenantId={} medium={}", tenantId, channel, e);
            return SendOutcome.withoutGateway(new SendResult.PermanentFailure(
                    "The gateway's credentials could not be decrypted; re-save the gateway credentials"));

        } catch (RuntimeException e) {
            // Backstop: anything unexpected. A temporary failure, so the message is retried, not lost.
            log.error("Unexpected error while sending: tenantId={} gatewayId={} medium={}",
                    tenantId, gatewayId, channel, e);
            return new SendOutcome(
                    new SendResult.TemporaryFailure(
                            "Unexpected error while sending (" + e.getClass().getSimpleName() + ")"),
                    gatewayId);
        }
    }
}
