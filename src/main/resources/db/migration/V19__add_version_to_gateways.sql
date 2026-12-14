-- Optimistic locking for gateways: every update bumps this number, and an update made from a
-- stale copy is rejected instead of silently overwriting a newer change. Needed because
-- settings and credentials are replaced by SEPARATE operations, each validated against the
-- other half as it was when read, and because two default-gateway switches can race.
-- The DEFAULT only backfills existing rows; Hibernate manages the value from here on.

ALTER TABLE gateways
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
