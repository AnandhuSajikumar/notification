package com.nodev.notification.bl.sender;

import com.nodev.notification.bl.entity.enums.Channel;
import com.nodev.notification.bl.template.BuiltMessage;

import java.util.List;
import java.util.Map;

/**
 * Code for ONE provider type (SMTP, a given SMS provider, a WhatsApp provider) (#1).
 * The only place that talks to a provider, and therefore the only place that knows
 * what the provider's errors mean (#15) and what its gateway needs (#19).
 *
 * M is the kind of finished message this adapter's medium sends, so an email adapter
 * can never be handed an SMS (same idea as MessageBuilder).
 */
public interface ProviderAdapter<M extends BuiltMessage> {

    /** The medium this adapter serves. */
    Channel channel();

    /**
     * Stable identifier stored on gateways (gateways.provider_type), e.g. "smtp".
     * Never rename one that gateways already use.
     */
    String providerType();

    /**
     * Checks a gateway's settings (not secret) and credentials (secret) when a tenant saves
     * them. Each adapter owns its own rules, since every provider needs different things.
     * Nothing else enforces the following, so each adapter MUST:
     *  - reject fields it does not know (otherwise junk ends up in the stored settings and
     *    credentials), and check required fields, types and ranges;
     *  - report ALL problems together, so the tenant can fix everything in one go;
     *  - name the field in each problem, and NEVER include a value in it: a problem sentence
     *    reaches the tenant, and a credential value must not appear in a response or a log;
     *  - stay local: no network call (whether the credentials really work is not checked here);
     *  - never throw for bad input. Both maps are never null (empty when nothing was supplied).
     *
     * Returns the problems, or an empty list if the values are acceptable. The gateway
     * service turns a non-empty list into one InvalidGatewayConfigException.
     */
    List<String> validate(Map<String, Object> settings, Map<String, String> credentials);

    /**
     * Hands the message to the provider, using the gateway's settings and credentials.
     *
     * Expected failures (timeout, provider 5xx, throttled, invalid address, rejected
     * credentials) are RETURNED as TemporaryFailure or PermanentFailure, never thrown.
     * Accepted means the provider took the message, not that it was delivered.
     * Must be called with no database transaction open: this is real network I/O.
     *
     * A gateway may have been saved before the adapter learned a new field, so validate()
     * having passed once is no guarantee. send() re-checks what it needs and returns a
     * PermanentFailure with a clear reason (naming the field) instead of crashing.
     */
    SendResult send(M message, String address, GatewayConfig gateway);
}
