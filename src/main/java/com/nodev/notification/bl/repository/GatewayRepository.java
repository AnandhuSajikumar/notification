package com.nodev.notification.bl.repository;

import com.nodev.notification.bl.entity.Gateway;
import com.nodev.notification.bl.entity.enums.Channel;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface GatewayRepository extends JpaRepository<Gateway, Long> {

    // The tenant's default ACTIVE gateway for a medium (#2). At most one row can match:
    // the partial unique index uq_gateway_default_per_medium (V10) guarantees it. Always
    // tenant-scoped (#38). Explicit query so the boolean field name (isDefault) can't be
    // misread by the derived-query parser, and the status is a literal in the query (not a
    // bind parameter) to match that partial index. Empty means no usable gateway.
    @Query("SELECT g FROM Gateway g WHERE g.tenant.id = :tenantId AND g.medium = :medium "
            + "AND g.isDefault = true "
            + "AND g.status = com.nodev.notification.bl.entity.enums.GatewayStatus.ACTIVE")
    Optional<Gateway> findDefaultActive(@Param("tenantId") Long tenantId,
                                        @Param("medium") Channel medium);

    // One gateway of this tenant. The tenant is part of the lookup, so another tenant's id
    // is simply "not found" and its existence is never revealed (GatewayNotFoundException).
    Optional<Gateway> findByIdAndTenant_Id(Long id, Long tenantId);

    // All of a tenant's gateways, disabled ones included (they are never deleted, #20).
    // A tenant has a handful at most, so this is deliberately not paged.
    List<Gateway> findByTenant_IdOrderByIdAsc(Long tenantId);
}
