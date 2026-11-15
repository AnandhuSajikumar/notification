-- Subscribers become tenant-owned: recipient_id is unique PER TENANT, not globally.
--
-- Existing rows are test data from before tenants existed and have no tenant to
-- belong to, so they are deleted (same reasoning as V12). On a fresh database
-- this deletes nothing. Runs after V12, which already emptied
-- notification_requests, so the foreign key from notifications cannot block it.

DELETE FROM subscribers;

ALTER TABLE subscribers
    ADD COLUMN tenant_id BIGINT NOT NULL REFERENCES tenants(id);

ALTER TABLE subscribers DROP CONSTRAINT uq_subscriber_recipient_id;

-- Also serves as the index for the per-request lookup by (tenant, recipient).
ALTER TABLE subscribers
    ADD CONSTRAINT uq_subscriber_tenant_recipient UNIQUE (tenant_id, recipient_id);
