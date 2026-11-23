package com.nodev.notification.bl.repository;

import com.nodev.notification.bl.entity.Tenant;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TenantRepository extends JpaRepository<Tenant, Long> {
}
