-- gateways: a tenant's configured instance of one provider for one medium.
-- Settings (non-secret) and credentials (secret, stored encrypted) are kept
-- separate. Gateways are disabled, never hard-deleted, because delivery
-- attempts reference the gateway they used.

CREATE SEQUENCE gateways_seq
    INCREMENT BY 50   -- must match @SequenceGenerator(allocationSize = 50) in Gateway.java
    START WITH 1;

CREATE TABLE gateways (
    id                     BIGINT       PRIMARY KEY DEFAULT nextval('gateways_seq'),
    tenant_id              BIGINT       NOT NULL REFERENCES tenants(id),
    medium                 VARCHAR(16)  NOT NULL,
    provider_type          VARCHAR(64)  NOT NULL,   -- stable identifier; valid values live in code (adapters)
    label                  VARCHAR(64)  NOT NULL,
    settings               JSONB        NOT NULL DEFAULT '{}'::jsonb,  -- non-secret: host, port, sender id...
    credentials_encrypted  TEXT         NOT NULL,   -- ciphertext only; never returned from any API
    encryption_key_version INT          NOT NULL,   -- which master key encrypted this row (rotation)
    is_default             BOOLEAN      NOT NULL DEFAULT FALSE,
    status                 VARCHAR(16)  NOT NULL DEFAULT 'ACTIVE',
    created_at             TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at             TIMESTAMPTZ  NOT NULL DEFAULT now(),

    -- Must match the Channel enum. Adding a medium (e.g. WHATSAPP) later means
    -- adding it to the enum AND altering this constraint (and the other tables' channel checks).
    CONSTRAINT chk_gateway_medium CHECK (medium IN ('EMAIL', 'SMS', 'PUSH')),
    CONSTRAINT chk_gateway_status CHECK (status IN ('ACTIVE', 'DISABLED'))
);

-- At most one ACTIVE default gateway per tenant per medium, enforced by the
-- database itself. Same partial-index idea as the V2 / V3 indexes.
CREATE UNIQUE INDEX uq_gateway_default_per_medium
    ON gateways (tenant_id, medium)
    WHERE is_default = TRUE AND status = 'ACTIVE';

-- Listing a tenant's gateways / finding candidates by medium.
CREATE INDEX idx_gateways_tenant_medium ON gateways (tenant_id, medium);
