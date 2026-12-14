package com.nodev.notification.bl.entity;

import com.nodev.notification.bl.entity.enums.Channel;
import com.nodev.notification.bl.entity.enums.GatewayStatus;
import io.hypersistence.utils.hibernate.type.json.JsonType;
import jakarta.persistence.*;
import lombok.Getter;
import org.hibernate.annotations.Type;

import java.time.Instant;
import java.util.Map;


@Entity
@Table(name = "gateways")
@Getter
public class Gateway {

    public Gateway(Tenant tenant, Channel medium, String providerType, String label,
                   Map<String, Object> settings, String credentialsEncrypted,
                   int encryptionKeyVersion) {
        this.tenant = tenant;
        this.medium = medium;
        this.providerType = providerType;
        this.label = label;
        this.settings = settings;
        this.credentialsEncrypted = credentialsEncrypted;
        this.encryptionKeyVersion = encryptionKeyVersion;
    }

    protected Gateway() {
    }

    @Id
    @SequenceGenerator(name = "gateway_seq_gen", sequenceName = "gateways_seq", allocationSize = 50)
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "gateway_seq_gen")
    private Long id;

    // Optimistic locking (V19): a change made from a stale copy fails at flush with an
    // optimistic-locking exception instead of overwriting a newer change.
    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tenant_id", nullable = false)
    private Tenant tenant;

    @Enumerated(EnumType.STRING)
    @Column(name = "medium", nullable = false)
    private Channel medium;

    @Column(name = "provider_type", nullable = false)
    private String providerType;

    @Column(name = "label", nullable = false)
    private String label;

    @Type(JsonType.class)
    @Column(name = "settings", columnDefinition = "jsonb", nullable = false)
    private Map<String, Object> settings;

    @Column(name = "credentials_encrypted", nullable = false)
    private String credentialsEncrypted;

    @Column(name = "encryption_key_version", nullable = false)
    private int encryptionKeyVersion;

    @Column(name = "is_default", nullable = false)
    private boolean isDefault = false;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private GatewayStatus status = GatewayStatus.ACTIVE;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public void markDefault() {
        this.isDefault = true;
    }

    public void clearDefault() {
        this.isDefault = false;
    }

    public void updateSettings(Map<String, Object> newSettings) {
        this.settings = newSettings;
    }

    public void replaceCredentials(String newCredentialsEncrypted, int newKeyVersion) {
        this.credentialsEncrypted = newCredentialsEncrypted;
        this.encryptionKeyVersion = newKeyVersion;
    }

    public void disable() {
        this.status = GatewayStatus.DISABLED;
    }

    public void enable() {
        this.status = GatewayStatus.ACTIVE;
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
