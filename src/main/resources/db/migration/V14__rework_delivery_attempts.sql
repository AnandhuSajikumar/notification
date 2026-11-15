-- Rework delivery_attempts for the multi-tenant design:
--   + tenant, gateway reference (nullable), provider message id, failure reason
--   result: SUCCESS | TEMPORARY_FAILURE | PERMANENT_FAILURE (was SUCCESS | FAILURE)
--   - webhook_status / webhook_received_at (delivery webhooks are not being built)
--   retry-due partial index now targets TEMPORARY_FAILURE
--
-- V12 already emptied this table; the DELETE below is a safeguard in case rows
-- were written between V12 and this migration. They would have no tenant to
-- belong to. (One statement, so the self-referencing parent_attempt_id FK is no problem.)

DELETE FROM delivery_attempts;

ALTER TABLE delivery_attempts
    ADD COLUMN tenant_id           BIGINT NOT NULL REFERENCES tenants(id),
    ADD COLUMN gateway_id          BIGINT REFERENCES gateways(id),   -- nullable: may fail before any gateway is chosen
    ADD COLUMN provider_message_id VARCHAR(255),
    ADD COLUMN failure_reason      VARCHAR(500);

-- Dropping the columns also drops chk_delivery_webhook_status.
ALTER TABLE delivery_attempts
    DROP COLUMN webhook_status,
    DROP COLUMN webhook_received_at;

-- Result: three sender outcomes.
ALTER TABLE delivery_attempts DROP CONSTRAINT chk_delivery_result;
ALTER TABLE delivery_attempts
    ADD CONSTRAINT chk_delivery_result
        CHECK (result IS NULL OR result IN ('SUCCESS', 'TEMPORARY_FAILURE', 'PERMANENT_FAILURE'));

-- The retry scheduler's partial index must follow the new value. Only temporary
-- failures with a retry scheduled are ever due. The matching native query in
-- DeliveryAttemptRepository also hardcodes 'FAILURE' and must be changed to
-- 'TEMPORARY_FAILURE', as a literal, so the planner can use this index.
DROP INDEX idx_delivery_attempts_retry_due;
CREATE INDEX idx_delivery_attempts_retry_due
    ON delivery_attempts (next_retry_at)
    WHERE result = 'TEMPORARY_FAILURE' AND next_retry_at IS NOT NULL;
