package com.nodev.notification.bl.template;

import com.nodev.notification.bl.entity.Template;
import com.nodev.notification.bl.entity.TemplateVersion;
import com.nodev.notification.bl.entity.Tenant;
import com.nodev.notification.bl.entity.enums.Channel;
import com.nodev.notification.bl.entity.enums.TemplateStatus;
import com.nodev.notification.bl.repository.TemplateRepository;
import com.nodev.notification.bl.repository.TemplateVersionRepository;
import com.nodev.notification.bl.repository.TenantRepository;
import com.nodev.notification.exceptionHandler.TemplateKeyTakenException;
import com.nodev.notification.exceptionHandler.TemplateNotFoundException;
import com.nodev.notification.exceptionHandler.TemplateVersionNotFoundException;
import com.nodev.notification.exceptionHandler.TenantNotFoundException;
import jakarta.mail.search.SearchTerm;
import jakarta.transaction.SystemException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Service
@Slf4j
@RequiredArgsConstructor
public class TemplateService {
    private final MessageBuilderRegistry builderRegistry;
    private final TenantRepository tenantRepository;
    private final TemplateRepository templateRepository;
    private final TemplateVersionRepository templateVersionRepository;

    @Transactional
    public TemplateVersion createTemplate(Long tenantID, String templateKey, Channel channel,
                                          TemplateType templateType, String name, Map<String, Object> content) {

        var builder = builderRegistry.forChannel(channel);

        Tenant tenant = tenantRepository.findById(tenantID)
                .orElseThrow(() -> new TenantNotFoundException(tenantID));

        if (templateRepository.findByTenant_IdAndTemplateKey(tenantID, templateKey).isPresent()) {
            throw new TemplateKeyTakenException(templateKey);
        }
        Set<String> placeholders = builder.validate(content);

        Template template = new Template(tenant, templateKey, channel, templateType, name);
        try {
            templateRepository.saveAndFlush(template);
        } catch (DataIntegrityViolationException ex) {
            throw new TemplateKeyTakenException(templateKey);
        }

        TemplateVersion first = new TemplateVersion(template, 1, content);
        first.publish(new ArrayList<>(placeholders));
        first.markLive();

        log.info("Created template id={} tenantId={} key={} channel={}", template.getId(), tenantID, templateKey, channel);
        return templateVersionRepository.save(first);
    }

    @Transactional
    public TemplateVersion createDraftVersion(Long tenantId, String templateKey, Map<String, Object> content) {
        Template template = lockActiveTemplate(tenantId, templateKey);
        int next = templateVersionRepository.findMaxVersionNumber(template.getId()) + 1;

        return templateVersionRepository.save(new TemplateVersion(template, next, content));

    }

    @Transactional
    public TemplateVersion updateDraft(Long tenantId, String templateKey, int versionNumber,
                                       Map<String, Object> content) {
        Template template = lockActiveTemplate(tenantId, templateKey);
        TemplateVersion templateVersion = findVersion(template, versionNumber);

        templateVersion.updateContent(content);
        return templateVersion;
    }


    @Transactional
    public TemplateVersion publishVersion(Long tenantId, String templateKey, int versionNumber) {
        Template template = lockActiveTemplate(tenantId, templateKey);
        TemplateVersion version = findVersion(template, versionNumber);

        Set<String> placeholders = builderRegistry.forChannel(template.getChannel()).validate(version.getContent());
        version.publish(new ArrayList<>(placeholders));

        return version;
    }

    @Transactional
    public TemplateVersion makeLive(Long tenantId, String templateKey, int versionNumber) {
        Template template = lockActiveTemplate(tenantId, templateKey);
        TemplateVersion target = findVersion(template, versionNumber);

        if (target.isLive()) {
            return target;   // already live: nothing to do
        }

        // Check BEFORE touching the current live version, so a rejected request changes nothing.
        target.requireCanBeLive();

        Optional<TemplateVersion> current = templateVersionRepository.findLiveVersion(template.getId());
        current.ifPresent(live -> {
            live.clearLive();
            templateVersionRepository.saveAndFlush(live);
        });

        target.markLive();
        return templateVersionRepository.save(target);
    }

    /**
     * Archives a version. The live version cannot be archived (rejected by the entity, #24).
     */
    @Transactional
    public TemplateVersion archiveVersion(Long tenantId, String templateKey, int versionNumber) {
        Template template = lockActiveTemplate(tenantId, templateKey);
        TemplateVersion version = findVersion(template, versionNumber);

        version.archive();
        return version;
    }

    /**
     * Archives a template: new requests are rejected, history stays, and the key stays reserved (#23).
     */
    @Transactional
    public Template archiveTemplate(Long tenantId, String templateKey) {
        Template template = lockActiveTemplate(tenantId, templateKey);

        template.archive();
        return template;
    }


    @Transactional(readOnly = true)
    public TemplateVersion getLiveVersion(Long tenantId, String templateKey) {
        Template template = templateRepository.findByTenant_IdAndTemplateKey(tenantId, templateKey)
                .filter(found -> found.getStatus() == TemplateStatus.ACTIVE)
                .orElseThrow(() -> new TemplateNotFoundException(templateKey));

        // A template always has exactly one live version (#25), so a missing one is a data
        // problem, not something the caller did.
        return templateVersionRepository.findLiveVersion(template.getId())
                .orElseThrow(() -> new IllegalStateException(
                        "Template " + template.getId() + " has no live version - data integrity issue"));
    }

    private Template lockActiveTemplate(Long tenantId, String templateKey) {
        return templateRepository.findForUpdate(tenantId, templateKey)
                .filter(found -> found.getStatus() == TemplateStatus.ACTIVE)
                .orElseThrow(() -> new TemplateNotFoundException(templateKey));
    }

    private TemplateVersion findVersion(Template template, int versionNumber) {
        return templateVersionRepository
                .findByTemplate_IdAndVersionNumber(template.getId(), versionNumber)
                .orElseThrow(() -> new TemplateVersionNotFoundException(template.getTemplateKey(), versionNumber));
    }
}
