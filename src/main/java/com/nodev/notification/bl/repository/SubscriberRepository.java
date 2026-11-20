package com.nodev.notification.bl.repository;

import com.nodev.notification.bl.entity.Subscriber;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface SubscriberRepository extends JpaRepository<Subscriber, Long> {

    // A recipientId is only unique within a tenant (#7), so every lookup names the tenant.

    Optional<Subscriber> findByTenant_IdAndRecipientId(Long tenantId, String recipientId);
}
