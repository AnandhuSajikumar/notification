package com.nodev.notification.bl.repository;

import com.nodev.notification.bl.entity.Template;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TemplateRepository extends JpaRepository<Template, Long> {

    // The key producers send (#21) is unique per tenant, archived templates included
    // (an archived key stays reserved), so the caller must check the status itself:
    // unknown and archived both mean "reject at the door" (#13).
    Optional<Template> findByTenant_IdAndTemplateKey(Long tenantId, String templateKey);
}
