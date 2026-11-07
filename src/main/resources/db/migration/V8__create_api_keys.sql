-- api_keys: one row per issued key. The raw key is never stored, only its hash.
-- A request is authenticated by hashing the incoming key and looking it up by
-- key_hash; the tenant is whoever owns that row (never taken from the request body).

CREATE SEQUENCE api_keys_seq
    INCREMENT BY 50   -- must match @SequenceGenerator(allocationSize = 50) in ApiKey.java
    START WITH 1;

CREATE TABLE api_keys (
    id            BIGINT       PRIMARY KEY DEFAULT nextval('api_keys_seq'),
    tenant_id     BIGINT       NOT NULL REFERENCES tenants(id),
    key_hash      VARCHAR(64)  NOT NULL,     -- hex of a SHA-256 hash (64 chars)
    key_prefix    VARCHAR(32)  NOT NULL,     -- display only, e.g. ntf_live_ab12
    label         VARCHAR(64)  NOT NULL,     -- e.g. "production server"
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    last_used_at  TIMESTAMPTZ,
    revoked_at    TIMESTAMPTZ,               -- NULL = active

    -- The per-request lookup: one indexed read by hash finds the key or nothing.
    CONSTRAINT uq_api_key_hash UNIQUE (key_hash)
);

-- Listing a tenant's own keys (management side).
CREATE INDEX idx_api_keys_tenant ON api_keys (tenant_id);
