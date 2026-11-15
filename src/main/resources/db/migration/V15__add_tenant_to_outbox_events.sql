-- Outbox events become tenant-owned, so the poller (which reads across tenants)
-- knows whose event each row is, and so row-level security can apply later.
--
-- V12 already emptied this table; the DELETE below is a safeguard in case rows
-- were written between V12 and this migration. Unpublished test events would
-- have no tenant to belong to.

DELETE FROM outbox_events;

ALTER TABLE outbox_events
    ADD COLUMN tenant_id BIGINT NOT NULL REFERENCES tenants(id);

-- The existing partial index on unpublished rows (idx_outbox_events_unpublished)
-- is unchanged: the poller still reads "oldest unpublished first", across tenants.
