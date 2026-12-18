-- A hash of the normalized request body, stored next to the idempotency key.
-- Same key + same fingerprint = a producer retry (return the original response).
-- Same key + different fingerprint = key reused for a different request (422).  (#37)
--
-- The column is required, so rows without one cannot exist. Any rows written since V12
-- are test data and are cleared (children first, because of the foreign keys). On a
-- fresh database this deletes nothing.

DELETE FROM delivery_attempts;
DELETE FROM outbox_events;
DELETE FROM notification_requests;

ALTER TABLE notification_requests
    ADD COLUMN request_fingerprint VARCHAR(64) NOT NULL;   -- hex of a SHA-256 hash (64 chars)
