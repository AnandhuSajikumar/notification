package com.nodev.notification.bl.repository;

import com.nodev.notification.bl.entity.Template;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface TemplateRepository extends JpaRepository<Template, Long> {

    // The key producers send (#21) is unique per tenant, archived templates included
    // (an archived key stays reserved), so the caller must check the status itself:
    // unknown and archived both mean "reject at the door" (#13).
    Optional<Template> findByTenant_IdAndTemplateKey(Long tenantId, String templateKey);

    // Same lookup, but takes a row lock (SELECT ... FOR UPDATE) until the transaction ends.
    // Every operation that changes a template's versions goes through this, so two such
    // operations on the same template run one after the other: no two drafts can get the
    // same version number, and two "make live" calls cannot interleave.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM Template t WHERE t.tenant.id = :tenantId AND t.templateKey = :templateKey")
    Optional<Template> findForUpdate(@Param("tenantId") Long tenantId, @Param("templateKey") String templateKey);
}
