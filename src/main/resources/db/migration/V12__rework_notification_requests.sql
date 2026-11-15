-- Rework notification_requests for the multi-tenant design:
--   + tenant, subscriber reference, pinned template version, failure reason
--   - recipient_id / template_id (plain strings), channel (now derived from the template)
--   idempotency key: unique per tenant instead of globally
--   status: PENDING, DISPATCHED, SENT, FAILED (webhook statuses dropped)
--
-- Old rows were test data whose template_id was a free-text string with no
-- tenant or template version to map to, so there is nothing meaningful to
-- migrate them to. They are deleted (children first, because of the foreign
-- keys). On a fresh database this deletes nothing.

DELETE FROM delivery_attempts;
DELETE FROM outbox_events;
DELETE FROM notification_requests;

ALTER TABLE notification_requests
    ADD COLUMN tenant_id           BIGINT NOT NULL REFERENCES tenants(id),
    ADD COLUMN subscriber_id       BIGINT NOT NULL REFERENCES subscribers(id),
    ADD COLUMN template_version_id BIGINT NOT NULL REFERENCES template_versions(id),
    ADD COLUMN failure_reason      VARCHAR(500);

-- Dropping a column also drops the CHECK constraint that only involves it
-- (chk_notification_channel goes with channel).
ALTER TABLE notification_requests
    DROP COLUMN recipient_id,
    DROP COLUMN template_id,
    DROP COLUMN channel;

-- Status: narrow the allowed values to the four still in use.
ALTER TABLE notification_requests DROP CONSTRAINT chk_notification_status;
ALTER TABLE notification_requests
    ADD CONSTRAINT chk_notification_status
        CHECK (status IN ('PENDING', 'DISPATCHED', 'SENT', 'FAILED'));

-- Idempotency: per tenant, not global.
ALTER TABLE notification_requests DROP CONSTRAINT uq_notification_idempotency_key;
ALTER TABLE notification_requests
    ADD CONSTRAINT uq_notification_tenant_idempotency_key UNIQUE (tenant_id, idempotency_key);

-- The failed-notifications list is tenant-scoped, so the status index leads with tenant.
DROP INDEX idx_notification_requests_status;
CREATE INDEX idx_notification_requests_tenant_status
    ON notification_requests (tenant_id, status);
