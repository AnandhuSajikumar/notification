package com.nodev.notification.bl.repository;

import com.nodev.notification.bl.entity.ApiKey;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ApiKeyRepository extends JpaRepository<ApiKey, Long> {

    // The per-request lookup (#16): hash the incoming key, find the row by that hash.
    // Served by the unique index on key_hash. Deliberately NOT tenant-scoped: this is
    // how the tenant is discovered in the first place.
    Optional<ApiKey> findByKeyHash(String keyHash);
}
