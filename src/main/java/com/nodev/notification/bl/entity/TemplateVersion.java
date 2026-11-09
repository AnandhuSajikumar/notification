package com.nodev.notification.bl.entity;

import com.nodev.notification.bl.entity.enums.TemplateVersionStatus;
import io.hypersistence.utils.hibernate.type.json.JsonType;
import jakarta.persistence.*;
import lombok.Getter;
import org.hibernate.annotations.Type;

import java.time.Instant;
import java.util.List;
import java.util.Map;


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

    @Type(JsonType.class)
    @Column(name = "required_placeholders", columnDefinition = "jsonb")
    private List<String> requiredPlaceholders;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;


    public void updateContent(Map<String, Object> newContent) {
        if (status != TemplateVersionStatus.DRAFT) {
            throw new IllegalStateException("Only a draft version can be edited");
        }
        this.content = newContent;
    }

    public void publish(List<String> placeholders) {
        if (status != TemplateVersionStatus.DRAFT) {
            throw new IllegalStateException("Only a draft version can be published");
        }
        this.requiredPlaceholders = placeholders;
        this.status = TemplateVersionStatus.PUBLISHED;
        this.publishedAt = Instant.now();
    }

    public void markLive() {
        if (status != TemplateVersionStatus.PUBLISHED) {
            throw new IllegalStateException("Only a published version can be made live");
        }
        this.isLive = true;
    }

    public void clearLive() {
        this.isLive = false;
    }

    public void archive() {
        if (isLive) {
            throw new IllegalStateException(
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
