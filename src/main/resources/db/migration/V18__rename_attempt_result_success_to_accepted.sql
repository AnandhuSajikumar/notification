-- A delivery attempt's good outcome is renamed SUCCESS -> ACCEPTED: the provider
-- took the message. It does not mean the person received it; that is confirmed
-- later by delivery webhooks. The notification status SENT is unchanged.
--
-- Order matters: the old CHECK would reject ACCEPTED, so drop it first, then
-- rewrite existing rows, then add the new CHECK.

ALTER TABLE delivery_attempts DROP CONSTRAINT chk_delivery_result;

UPDATE delivery_attempts SET result = 'ACCEPTED' WHERE result = 'SUCCESS';

ALTER TABLE delivery_attempts
    ADD CONSTRAINT chk_delivery_result
        CHECK (result IS NULL OR result IN ('ACCEPTED', 'TEMPORARY_FAILURE', 'PERMANENT_FAILURE'));
