package com.nodev.notification.bl.entity;

import com.nodev.notification.bl.entity.enums.TemplateVersionStatus;
import com.nodev.notification.exceptionHandler.InvalidTemplateContentException;
import com.nodev.notification.exceptionHandler.InvalidTemplateStateException;
import io.hypersistence.utils.hibernate.type.json.JsonType;
import jakarta.persistence.*;
import lombok.Getter;
import org.hibernate.annotations.Type;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * One version of a template's content. Lifecycle:
 *   DRAFT      editable; cannot be live
 *   PUBLISHED  frozen (content and placeholders never change); may be marked live
 *   ARCHIVED   frozen; cannot be made live or used for new requests, but stays
 *              readable so notifications already pinned to it keep working
 *
 * Exactly one version per template is live at any time (decision #25). The
 * database guarantees AT MOST one (partial unique index) and that a live
 * version is always PUBLISHED (check constraint); "at least one" comes from the
 * operations: creating a template creates version 1 already live, switching
 * live is one transaction, and archiving the live version is rejected.
 *
 * tenant is copied from the template (so it can never disagree with it) and is
 * kept on this row so row-level security can apply to this table directly.
 *
 * content is shaped per channel; the shape is checked when the version is
 * published, not by the database.
 */
@Entity
@Table(name = "template_versions")
@Getter
public class TemplateVersion {

    public TemplateVersion(Template template, int versionNumber, Map<String, Object> content) {
        this.template = template;
        this.tenant = template.getTenant();
        this.versionNumber = versionNumber;
        this.content = content;
    }

    // JPA only.
    protected TemplateVersion() {
    }

    @Id
    @SequenceGenerator(name = "template_version_seq_gen", sequenceName = "template_versions_seq", allocationSize = 50)
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "template_version_seq_gen")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "template_id", nullable = false, updatable = false)
    private Template template;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tenant_id", nullable = false, updatable = false)
    private Tenant tenant;

    @Column(name = "version_number", nullable = false, updatable = false)
    private int versionNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private TemplateVersionStatus status = TemplateVersionStatus.DRAFT;

    @Column(name = "is_live", nullable = false)
    private boolean isLive = false;

    @Type(JsonType.class)
    @Column(name = "content", columnDefinition = "jsonb", nullable = false)
    private Map<String, Object> content;

    // Captured at publish time so the per-request check never has to parse content.
    @Type(JsonType.class)
    @Column(name = "required_placeholders", columnDefinition = "jsonb")
    private List<String> requiredPlaceholders;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    // Drafts only.
    public void updateContent(Map<String, Object> newContent) {
        if (status != TemplateVersionStatus.DRAFT) {
            throw new InvalidTemplateStateException("Only a draft version can be edited");
        }
        this.content = newContent;
    }

    // Called after the publish-time validation has passed (#14).
    public void publish(List<String> placeholders) {
        if (status != TemplateVersionStatus.DRAFT) {
            throw new InvalidTemplateStateException("Only a draft version can be published");
        }
        this.requiredPlaceholders = placeholders;
        this.status = TemplateVersionStatus.PUBLISHED;
        this.publishedAt = Instant.now();
    }

    // Separate from markLive so the service can check BEFORE it clears the current live
    // version: that clear has to be flushed first because of the one-live-version index.
    public void requireCanBeLive() {
        if (status != TemplateVersionStatus.PUBLISHED) {
            throw new InvalidTemplateContentException("Only a published version can be made live");
        }
    }

    public void markLive() {
        requireCanBeLive();
        this.isLive = true;
    }

    public void clearLive() {
        this.isLive = false;
    }

    public void archive() {
        if (isLive) {
            throw new InvalidTemplateStateException(
                    "This version is live. Make another version live first, then archive this one.");
        }
        this.status = TemplateVersionStatus.ARCHIVED;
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
