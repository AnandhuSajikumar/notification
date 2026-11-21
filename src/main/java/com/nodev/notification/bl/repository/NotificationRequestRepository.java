package com.nodev.notification.bl.repository;

import com.nodev.notification.bl.entity.NotificationRequest;
import com.nodev.notification.bl.entity.enums.NotificationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;

public interface NotificationRequestRepository
        extends JpaRepository<NotificationRequest, Long>,
        JpaSpecificationExecutor<NotificationRequest> {

    // Idempotency lookup (#37): the key is unique per tenant, never global.
    // The old findByIdempotencyKey(String) is removed on purpose - without a tenant
    // it could match another tenant's row.
    Optional<NotificationRequest> findByTenant_IdAndIdempotencyKey(Long tenantId, String idempotencyKey);

    // Backs the tenant's failed-notifications list. Paginated on purpose: an unbounded
    // list of FAILED rows would grow without limit. The old findByStatus(status, pageable)
    // is removed for the same reason as above.
    Page<NotificationRequest> findByTenant_IdAndStatus(Long tenantId, NotificationStatus status, Pageable pageable);
}
