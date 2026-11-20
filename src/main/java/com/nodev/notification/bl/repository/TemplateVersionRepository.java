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
    @Query("SELECT v FROM TemplateVersion v WHERE v.template.id = :templateId AND v.isLive = true")
    Optional<TemplateVersion> findLiveVersion(@Param("templateId") Long templateId);
}
