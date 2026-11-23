package com.nodev.notification.bl.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Getter
@Entity
@Table(name = "api_keys")
public class ApiKey {

    public ApiKey(Tenant tenant, String keyHash, String keyPrefix, String label) {
        this.tenant = tenant;
        this.keyHash = keyHash;
        this.keyPrefix = keyPrefix;
        this.label = label;
    }

    protected ApiKey() {
    }

    @Id
    @SequenceGenerator(name = "api_key_seq_gen", sequenceName = "api_keys_seq", allocationSize = 50)
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "api_key_seq_gen")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tenant_id", nullable = false)
    private Tenant tenant;

    @Column(name = "key_hash", nullable = false, unique = true)
    private String keyHash;

    @Column(name = "key_prefix", nullable = false)
    private String keyPrefix;

    @Column(name = "label", nullable = false)
    private String label;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "last_used_at")
    private Instant lastUsedAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    private boolean isRevoked() {
        return revokedAt != null;
    }

    private void revoke() {
        if (revokedAt == null) revokedAt = Instant.now();
    }

    private void markUsed(Instant at) {
        this.lastUsedAt = at;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }
}
