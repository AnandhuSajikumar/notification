package com.nodev.notification.bl.entity;

import com.nodev.notification.bl.entity.enums.AttemptResult;
import com.nodev.notification.bl.entity.enums.Channel;
import jakarta.persistence.*;
import lombok.Getter;

import java.time.Instant;

/**
 * One concrete try at delivering a notification. parentAttempt is null for
 * the first try; set when this attempt exists because an earlier one failed
 * (retry = same channel, fallback = different channel).
 *
 * gateway is nullable on purpose: an attempt can fail before any gateway is
 * chosen (e.g. the tenant has no default gateway for the medium, which is a
 * permanent failure), and there is then nothing to reference.
 *
 * Webhook fields are gone: delivery webhooks are not being built.
 */
@Entity
@Table(name = "delivery_attempts")
@Getter
public class DeliveryAttempt {

    // JPA only.
    protected DeliveryAttempt() {
    }

    public DeliveryAttempt(NotificationRequest notification, DeliveryAttempt parentAttempt,
                           Channel channel, int attemptNumber) {
        this.notification = notification;
        this.tenant = notification.getTenant();   // can never disagree with the notification's tenant
        this.parentAttempt = parentAttempt;
        this.channel = channel;
        this.attemptNumber = attemptNumber;       // parameter on the right-hand side, never this.attemptNumber
    }

    @Id
    @SequenceGenerator(name = "delivery_attempt_seq_gen", sequenceName = "delivery_attempts_seq", allocationSize = 50)
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "delivery_attempt_seq_gen")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tenant_id", nullable = false, updatable = false)
    private Tenant tenant;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "notification_id", nullable = false)
    private NotificationRequest notification;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_attempt_id")
    private DeliveryAttempt parentAttempt;

    // The gateway that carried this attempt; null if none was ever selected.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "gateway_id")
    private Gateway gateway;

    @Enumerated(EnumType.STRING)
    @Column(name = "channel", nullable = false)
    private Channel channel;

    @Column(name = "attempt_number", nullable = false)
    private Integer attemptNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "result")
    private AttemptResult result;   // null until the attempt completes

    // The provider's own id for the sent message, when it gives one (tracing).
    @Column(name = "provider_message_id")
    private String providerMessageId;

    // Why this attempt failed. Capped at 500 chars (matches the column).
    @Column(name = "failure_reason", length = 500)
    private String failureReason;

    // Set only for TEMPORARY_FAILURE with a retry still allowed.
    @Column(name = "next_retry_at")
    private Instant nextRetryAt;

    @Column(name = "dispatched_at", nullable = false)
    private Instant dispatchedAt;

    public void useGateway(Gateway gateway) {
        this.gateway = gateway;
    }

    public void markAccepted(String providerMessageId) {
        this.result = AttemptResult.ACCEPTED;
        this.providerMessageId = providerMessageId;
        this.failureReason = null;
        this.nextRetryAt = null;
    }

    // nextRetryAt == null means retries are exhausted.
    public void markTemporaryFailure(String reason, Instant nextRetryAt) {
        this.result = AttemptResult.TEMPORARY_FAILURE;
        this.failureReason = reason;
        this.nextRetryAt = nextRetryAt;
    }

    public void markPermanentFailure(String reason) {
        this.result = AttemptResult.PERMANENT_FAILURE;
        this.failureReason = reason;
        this.nextRetryAt = null;
    }

    // Called once this attempt has spawned its retry, so it stops matching
    // the retry-due query.
    public void markRetryScheduled() {
        this.nextRetryAt = null;
    }

    @PrePersist
    void onCreate() {
        if (dispatchedAt == null) {
            dispatchedAt = Instant.now();
        }
    }
}
