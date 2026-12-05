package com.nodev.notification.bl.service;

import com.nodev.notification.bl.entity.NotificationRequest;
import com.nodev.notification.bl.entity.OutboxEvent;
import com.nodev.notification.bl.entity.Template;
import com.nodev.notification.bl.entity.TemplateVersion;
import com.nodev.notification.bl.entity.enums.Channel;
import com.nodev.notification.bl.template.TemplateService;
import com.nodev.notification.bl.template.TemplateVariables;
import com.nodev.notification.exceptionHandler.DuplicateNotificationException;
import com.nodev.notification.exceptionHandler.IdempotencyKeyReuseException;
import com.nodev.notification.exceptionHandler.RateLimitExceededException;
import com.nodev.notification.exceptionHandler.RecipientUnreachableException;
import com.nodev.notification.model.CreateNotificationRequest;
import com.nodev.notification.bl.repository.NotificationRequestRepository;
import com.nodev.notification.bl.repository.OutboxEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.Optional;

@Service
@Slf4j
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRequestRepository notificationRequestRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final RateLimiter rateLimiter;
    private final RecipientNormalizer recipientNormalizer;
    private final RequestFingerprinter requestFingerprinter;
    private final SubscriberService subscriberService;
    private final TemplateService templateService;
    private final NotificationRecorder notificationRecorder;

    @Transactional
    public NotificationRequest createNotification(Long tenantId ,CreateNotificationRequest request) {
        CreateNotificationRequest.Recipient recipient =  request.getRecipient();
        //normalize the contact details
        ContactDetails contact = recipientNormalizer
                .normalize( recipient.getEmail(), recipient.getPhone(), recipient.getPushToken());

        // derive the fingerprint
        String fingerprint = requestFingerprinter.fingerprint(
                request.getTemplateKey(), recipient.getId(), contact, request.getVariables());

        //same idempotency key then find if replay or reject
        Optional<NotificationRequest> existing = notificationRequestRepository
                .findByTenant_IdAndIdempotencyKey(tenantId, request.getIdempotencyKey());
        if(existing.isPresent()){
            return replayOrReject(existing.get(), fingerprint, request.getIdempotencyKey());
        }

        //live and active template?
        TemplateVersion version =  templateService.getLiveVersion(tenantId, request.getTemplateKey());
        Channel channel = version.getTemplate().getChannel();

        // Recipient: the recipient id to use, or a 400 if there is no way to reach them.
        String recipientId = resolveRecipientId(tenantId, recipient.getId(), contact, channel);

        // 4. Variables against the placeholders stored on the pinned version (#13).
        TemplateVariables.validate(version.getRequiredPlaceholders(), request.getVariables());

        //rate limit per tenant
        if (!rateLimiter.allow(tenantId, recipientId)) {
            throw new RateLimitExceededException(request.getRecipient().getId());
        }

        var subscriber =  subscriberService.upsert(tenantId, recipientId, contact);

        return notificationRecorder.record(tenantId, subscriber.getId(), version.getId(),
                request.getVariables(), request.getIdempotencyKey(), fingerprint);

    }

    private Map<String, Object> buildEventPayload(NotificationRequest notification) {
        return Map.of(
                "notificationId", notification.getId(),
                "subscriberId", notification.getSubscriber(),
                "templateId", notification.getTemplateVersion(),
                "payload", notification.getPayload()
        );
    }

    private NotificationRequest replayOrReject(NotificationRequest existing, String fingerprint, String key){
        if(existing.getRequestFingerprint().equals(fingerprint)){
            log.info("Idempotent replay: returning notification id={} for key={}", existing.getId(), key);
            return existing;
        }
        throw new IdempotencyKeyReuseException(key);
    }

    private String resolveRecipientId(Long tenantId, String suppliedId, ContactDetails contact, Channel channel){
        String suppliedAddress = contact.addressFor(channel);

        if (suppliedId != null) {

            if (suppliedAddress == null && !savedContactCovers(tenantId, suppliedId, channel)) {
                throw new RecipientUnreachableException(channel);
            }
            return suppliedId;
        }

        // No id: derive one from the address, which therefore has to be there (#35).
        if (suppliedAddress == null) {
            throw new RecipientUnreachableException(channel);
        }
        return recipientNormalizer.deriveId(channel, suppliedAddress);
    }

    private boolean savedContactCovers(Long tenantId, String recipientId, Channel channel) {
        return subscriberService.find(tenantId, recipientId)
                .map(saved -> new ContactDetails(saved.getEmail(), saved.getPhone(), saved.getPushToken()))
                .map(saved -> saved.addressFor(channel) != null)
                .orElse(false);
    }
}
