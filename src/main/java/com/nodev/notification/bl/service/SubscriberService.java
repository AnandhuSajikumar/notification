package com.nodev.notification.bl.service;

import com.nodev.notification.bl.entity.Subscriber;
import com.nodev.notification.bl.repository.SubscriberRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * A tenant's saved contacts (#6, #7, #32). The tenant is always an explicit parameter (#38).
 * Contact details passed in must already be normalised (see RecipientNormalizer).
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class SubscriberService {

    private final SubscriberRepository subscriberRepository;
    private final SubscriberUpserter subscriberUpserter;

    @Transactional(readOnly = true)
    public Optional<Subscriber> find(Long tenantId, String recipientId) {
        return subscriberRepository.findByTenant_IdAndRecipientId(tenantId, recipientId);
    }

    /**
     * Creates the subscriber, or merges the supplied details into the existing one. Not
     * @Transactional itself: each attempt runs in its own transaction (SubscriberUpserter),
     * so a lost creation race can be retried instead of poisoning a surrounding transaction.
     */
    public Subscriber upsert(Long tenantId, String recipientId, ContactDetails contact) {
        try {
            return subscriberUpserter.upsertOnce(tenantId, recipientId, contact);
        } catch (DataIntegrityViolationException e) {
            // Two requests created the same new recipient at the same moment and the other
            // one won. The row exists now, so the second attempt takes the merge path.
            log.debug("Lost a subscriber creation race for tenantId={}, retrying as a merge", tenantId);
            return subscriberUpserter.upsertOnce(tenantId, recipientId, contact);
        }
    }
}
