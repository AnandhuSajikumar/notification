package com.nodev.notification.bl.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * A tenant's saved contact: recipientId is the tenant's own opaque identifier
 * for the person ("user 123"), unique PER TENANT (two tenants can both have a
 * "123"). Created either by an explicit sync or by an inline recipient on a
 * send request (#6); the next request can then refer to it by recipientId.
 */
@Entity
@Table(name = "subscribers")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Subscriber {

    @Id
    @SequenceGenerator(name = "subscriber_seq_gen", sequenceName = "subscribers_seq", allocationSize = 50)
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "subscriber_seq_gen")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tenant_id", nullable = false, updatable = false)
    private Tenant tenant;

    // Uniqueness is (tenant_id, recipient_id) in the migration, not a
    // column-level unique=true, which would make it global.
    @Column(name = "recipient_id", nullable = false, updatable = false)
    private String recipientId;

    @Column(name = "email")
    private String email;

    @Column(name = "phone")
    private String phone;

    @Column(name = "push_token")
    private String pushToken;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public Subscriber(Tenant tenant, String recipientId, String email, String phone, String pushToken) {
        this.tenant = tenant;
        this.recipientId = recipientId;
        this.email = email;
        this.phone = phone;
        this.pushToken = pushToken;
    }

    // Merge semantics (#32): only fields that are actually supplied (non-null)
    // are updated; anything left out keeps its saved value. So an inline
    // recipient carrying just an email cannot wipe a saved phone number.
    // Callers should reject blank strings before this point - a blank is
    // "supplied", not "missing".
    public void mergeContactInfo(String email, String phone, String pushToken) {
        if (email != null) {
            this.email = email;
        }
        if (phone != null) {
            this.phone = phone;
        }
        if (pushToken != null) {
            this.pushToken = pushToken;
        }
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
