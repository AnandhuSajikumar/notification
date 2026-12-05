package com.nodev.notification.bl.entity;

import com.nodev.notification.bl.entity.enums.NotificationStatus;
import io.hypersistence.utils.hibernate.type.json.JsonType;
import jakarta.persistence.*;
import lombok.Getter;
import org.hibernate.annotations.Type;

import java.time.Instant;
import java.util.Map;

/**
 * One accepted request to notify one recipient. The channel is not stored
 * here: it is determined by the pinned template version's template (#5), so a
 * stored copy could only ever disagree with it.
 *
 * The idempotency key is unique per tenant (enforced by the migration's
 * composite unique constraint), not globally. payload holds only the values
 * for the template's placeholders (#13).
 */
@Entity
@Table(name = "notification_requests")
@Getter
public class NotificationRequest {

    public NotificationRequest(Tenant tenant, Subscriber subscriber, TemplateVersion templateVersion,
                               Map<String, Object> payload, String idempotencyKey,
                               String requestFingerprint) {
        this.tenant = tenant;
        this.subscriber = subscriber;
        this.templateVersion = templateVersion;
        this.payload = payload;
        this.idempotencyKey = idempotencyKey;
        this.requestFingerprint = requestFingerprint;
    }

    // JPA only.
    protected NotificationRequest() {
    }

    @Id
    @SequenceGenerator(name = "notif_req_seq_gen", sequenceName = "notification_requests_seq", allocationSize = 50)
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "notif_req_seq_gen")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tenant_id", nullable = false, updatable = false)
    private Tenant tenant;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "subscriber_id", nullable = false, updatable = false)
    private Subscriber subscriber;

    // The version that was live when this request was accepted (#11). Retries
    // render this exact version even if another goes live later.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "template_version_id", nullable = false, updatable = false)
    private TemplateVersion templateVersion;

    // Uniqueness is (tenant_id, idempotency_key) in the migration, not a
    // column-level unique=true, which would make it global.
    @Column(name = "idempotency_key", nullable = false, updatable = false)
    private String idempotencyKey;

    // Hash of the normalized request body (#37): lets a repeat with the same key be
    // recognised as a retry (same fingerprint) or a conflicting reuse (different one).
    @Column(name = "request_fingerprint", nullable = false, updatable = false, length = 64)
    private String requestFingerprint;

    @Type(JsonType.class)
    @Column(name = "payload", columnDefinition = "jsonb", nullable = false, updatable = false)
    private Map<String, Object> payload;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private NotificationStatus status = NotificationStatus.PENDING;

    // Why it ended up FAILED. Capped at 500 chars (matches the column), so
    // callers should truncate long provider messages before storing.
    @Column(name = "failure_reason", length = 500)
    private String failureReason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public void markDispatched() {
        this.status = NotificationStatus.DISPATCHED;
    }

    public void markSent() {
        this.status = NotificationStatus.SENT;
        this.failureReason = null;
    }

    public void markFailed(String reason) {
        this.status = NotificationStatus.FAILED;
        this.failureReason = reason;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
        updatedAt = Instant.now();
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }
}
