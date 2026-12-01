package com.nodev.notification.bl.entity;

import com.nodev.notification.bl.entity.enums.Channel;
import com.nodev.notification.bl.entity.enums.TemplateStatus;
import com.nodev.notification.bl.template.TemplateType;
import jakarta.persistence.*;
import lombok.Getter;

import java.time.Instant;

/**
 * A tenant's template: the stable identity producers refer to by key
 * (e.g. "login-otp"). The wording itself lives in TemplateVersion rows.
 *
 * templateKey, channel and templateType are fixed after creation
 * (updatable = false, no setters): changing them would change the meaning of
 * every notification that already used this template. templateType is an
 * identifier from the platform's catalogue defined in code, so it is validated
 * by the application, not by a database constraint.
 *
 * Templates are archived, never hard-deleted, and an archived template keeps
 * its key reserved (uniqueness is on tenant + key regardless of status).
 */
@Entity
@Table(name = "templates")
@Getter
public class Template {

    public Template(Tenant tenant, String templateKey, Channel channel, TemplateType templateType, String name) {
        this.tenant = tenant;
        this.templateKey = templateKey;
        this.channel = channel;
        this.templateType = templateType;
        this.name = name;
    }

    protected Template() {
    }

    @Id
    @SequenceGenerator(name = "template_seq_gen", sequenceName = "templates_seq", allocationSize = 50)
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "template_seq_gen")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tenant_id", nullable = false, updatable = false)
    private Tenant tenant;

    @Column(name = "template_key", nullable = false, updatable = false)
    private String templateKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "channel", nullable = false, updatable = false)
    private Channel channel;

    @Enumerated(EnumType.STRING)
    @Column(name = "template_type", nullable = false, updatable = false)
    private TemplateType templateType;

    @Column(name = "name", nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private TemplateStatus status = TemplateStatus.ACTIVE;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public void rename(String newName) {
        this.name = newName;
    }

    public void archive() {
        this.status = TemplateStatus.ARCHIVED;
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
