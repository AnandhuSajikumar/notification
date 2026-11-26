package com.nodev.notification.bl.repository;

import com.nodev.notification.bl.entity.ApiKey;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

public interface ApiKeyRepository extends JpaRepository<ApiKey, Long> {

    // The per-request lookup (#16): hash the incoming key, find the row by that hash.
    // Served by the unique index on key_hash. Deliberately NOT tenant-scoped: this is
    // how the tenant is discovered in the first place.
    Optional<ApiKey> findByKeyHash(String keyHash);

    // Same lookup, but loads the tenant in the same query ("join fetch"). ApiKey.tenant
    // is LAZY, so without this, reading the tenant's status after the query has finished
    // would throw a LazyInitializationException. This is the one used by authentication.
    @Query("SELECT k FROM ApiKey k JOIN FETCH k.tenant WHERE k.keyHash = :keyHash")
    Optional<ApiKey> findWithTenantByKeyHash(@Param("keyHash") String keyHash);

    // "Last used" bookkeeping. A single conditional UPDATE: it only writes if the stored
    // value is missing or older than staleBefore, so a busy tenant does not rewrite the
    // same row on every request. Doing the check inside the UPDATE (not read-then-write
    // in Java) also keeps it correct when several app instances run. Returns the number
    // of rows changed (0 = was fresh enough, nothing written).
    @Modifying
    @Transactional
    @Query("UPDATE ApiKey k SET k.lastUsedAt = :now "
            + "WHERE k.id = :id AND (k.lastUsedAt IS NULL OR k.lastUsedAt < :staleBefore)")
    int touchLastUsed(@Param("id") Long id,
                      @Param("now") Instant now,
                      @Param("staleBefore") Instant staleBefore);
}
