package com.nodev.notification.bl.controller;

import com.nodev.notification.bl.service.ContactDetails;
import com.nodev.notification.bl.service.RecipientNormalizer;
import com.nodev.notification.bl.tenant.CurrentTenant;
import com.nodev.notification.model.GenericResponse;
import com.nodev.notification.model.UpsertSubscriberRequest;
import com.nodev.notification.bl.service.SubscriberService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/subscribers")
@RequiredArgsConstructor
public class SubscriberController {

    private final SubscriberService subscriberService;
    private final RecipientNormalizer recipientNormalizer;

    // PUT, not POST: idempotent by design - calling this again for the
    // same recipientId updates the record rather than creating a duplicate
    // or erroring, matching the "identify" pattern's semantics.
    @PutMapping("/{recipientId}")
    public ResponseEntity<GenericResponse<Void>> upsert(
            @CurrentTenant Long tenantId,
            @PathVariable String recipientId,
            @Valid @RequestBody UpsertSubscriberRequest request) {

        ContactDetails contact = recipientNormalizer.normalize(
                request.getEmail(), request.getPhone(), request.getPushToken());
        subscriberService.upsert(tenantId, recipientId, contact);

        return ResponseEntity
                .status(HttpStatus.OK)
                .body(GenericResponse.success("Subscriber synced", null));
    }
}
