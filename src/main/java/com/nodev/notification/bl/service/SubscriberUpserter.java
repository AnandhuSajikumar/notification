package com.nodev.notification.bl.service;

import com.nodev.notification.bl.entity.Subscriber;
import com.nodev.notification.bl.entity.Tenant;
import com.nodev.notification.bl.repository.SubscriberRepository;
import com.nodev.notification.bl.repository.TenantRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * One attempt at "create the subscriber, or merge into it", in a transaction of its OWN
 * (REQUIRES_NEW). Separate from SubscriberService so the call goes through Spring's proxy,
 * and so that when two requests create the same new recipient at once and one loses at the
 * unique constraint, only this small transaction is rolled back - SubscriberService can then
 * simply try again, and the row exists.
 */
@Service
@RequiredArgsConstructor
public class SubscriberUpserter {

    private final SubscriberRepository subscriberRepository;
    private final TenantRepository tenantRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Subscriber upsertOnce(Long tenantId, String recipientId, ContactDetails contact) {
        Optional<Subscriber> existing = subscriberRepository.findByTenant_IdAndRecipientId(tenantId, recipientId);

        if (existing.isPresent()) {
            Subscriber subscriber = existing.get();
            subscriber.mergeContactInfo(contact.email(), contact.phone(), contact.pushToken());   // #32
            return subscriberRepository.saveAndFlush(subscriber);
        }

        Tenant tenant = tenantRepository.getReferenceById(tenantId);
        // Flush now, so a lost race fails HERE, inside this transaction, where it can be handled.
        return subscriberRepository.saveAndFlush(
                new Subscriber(tenant, recipientId, contact.email(), contact.phone(), contact.pushToken()));
    }
}
