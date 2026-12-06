package com.nodev.notification.bl.repository;

import com.nodev.notification.bl.entity.TemplateVersion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface TemplateVersionRepository extends JpaRepository<TemplateVersion, Long> {

    // The version pinned onto a new notification (#11, #25). Explicit query so the
    // boolean field name (isLive) can't be misread by the derived-query parser.
    // At most one row can match: the partial unique index in V11 guarantees it.
    @Query("SELECT v FROM TemplateVersion v JOIN FETCH  V. template WHERE v.template.id = :templateId AND v.isLive = true")
    Optional<TemplateVersion> findLiveVersion(@Param("templateId") Long templateId);

    Optional<TemplateVersion> findByTemplate_IdAndVersionNumber(Long templateId, int versionNumber);

    // 0 when the template has no versions yet; the next draft is this + 1.
    @Query("SELECT COALESCE(MAX(v.versionNumber), 0) FROM TemplateVersion v WHERE v.template.id = :templateId")
    int findMaxVersionNumber(@Param("templateId") Long templateId);
}
