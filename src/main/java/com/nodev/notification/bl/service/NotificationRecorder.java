package com.nodev.notification.bl.service;

import com.nodev.notification.bl.entity.NotificationRequest;
import com.nodev.notification.bl.entity.OutboxEvent;
import com.nodev.notification.bl.entity.Subscriber;
import com.nodev.notification.bl.entity.TemplateVersion;
import com.nodev.notification.bl.entity.Tenant;
import com.nodev.notification.bl.repository.NotificationRequestRepository;
import com.nodev.notification.bl.repository.OutboxEventRepository;
import com.nodev.notification.bl.repository.SubscriberRepository;
import com.nodev.notification.bl.repository.TemplateVersionRepository;
import com.nodev.notification.bl.repository.TenantRepository;
import com.nodev.notification.exceptionHandler.RequestInProgressException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

/**
 * The one transaction of the send path: the notification and its outbox event are saved
 * together or not at all (the transactional outbox). A separate bean, like the other
 * recorders, so the call goes through Spring's proxy and @Transactional actually applies -
 * and so the Redis rate-limit check in NotificationService is NOT inside this transaction.
 *
 * Takes ids and loads lightweight references, so no detached entity from an earlier
 * transaction is ever attached to this one.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class NotificationRecorder {

    private final TenantRepository tenantRepository;
    private final SubscriberRepository subscriberRepository;
    private final TemplateVersionRepository templateVersionRepository;
    private final NotificationRequestRepository notificationRequestRepository;
    private final OutboxEventRepository outboxEventRepository;

    @Transactional
    public NotificationRequest record(Long tenantId, Long subscriberId, Long templateVersionId,
                                      Map<String, Object> variables, String idempotencyKey, String fingerprint) {
        Tenant tenant = tenantRepository.getReferenceById(tenantId);
        Subscriber subscriber = subscriberRepository.getReferenceById(subscriberId);
        TemplateVersion templateVersion = templateVersionRepository.getReferenceById(templateVersionId);

        NotificationRequest notification = new NotificationRequest(
                tenant, subscriber, templateVersion, variables, idempotencyKey, fingerprint);

        try {
            // Flush now so a racing duplicate (tenant, idempotency key) fails HERE, inside the
            // try, and not later at commit (the saveAndFlush lesson from the first version).
            notification = notificationRequestRepository.saveAndFlush(notification);
        } catch (DataIntegrityViolationException e) {
            // The real safety net (#37): the first request with this key is still being processed.
            log.warn("Idempotency key collision at DB level: tenantId={} key={}", tenantId, idempotencyKey);
            throw new RequestInProgressException(idempotencyKey);
        }

        // The event only says WHAT happened. The consumer reads contact details and content from
        // the database, so nothing sensitive travels through the outbox table or Kafka.
        outboxEventRepository.save(new OutboxEvent(
                tenant,
                notification.getId(),
                "NOTIFICATION_CREATED",
                Map.of("notificationId", notification.getId(), "tenantId", tenantId)));

        log.info("Created notification id={} tenantId={} status={}",
                notification.getId(), tenantId, notification.getStatus());
        return notification;
    }
}
