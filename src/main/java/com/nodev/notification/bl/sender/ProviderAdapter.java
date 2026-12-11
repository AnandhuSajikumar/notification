package com.nodev.notification.bl.sender;

import com.nodev.notification.bl.entity.enums.Channel;
import com.nodev.notification.bl.template.BuiltMessage;

/**
 * Code for ONE provider type (SMTP, a given SMS provider, a WhatsApp provider) (#1).
 * The only place that talks to a provider, and therefore the only place that knows
 * what the provider's errors mean (#15).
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
     * Hands the message to the provider, using the gateway's settings and credentials.
     *
     * Expected failures (timeout, provider 5xx, throttled, invalid address, rejected
     * credentials) are RETURNED as TemporaryFailure or PermanentFailure, never thrown.
     * Accepted means the provider took the message, not that it was delivered.
     * Must be called with no database transaction open: this is real network I/O.
     */
    SendResult send(M message, String address, GatewayConfig gateway);
}
