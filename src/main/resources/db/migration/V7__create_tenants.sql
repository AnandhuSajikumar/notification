-- tenants: the account that owns everything else (gateways, templates,
-- API keys, subscribers, notifications). Root table - no tenant column of
-- its own. Logins live in a separate users table, not here.

CREATE SEQUENCE tenants_seq
    INCREMENT BY 50   -- must match @SequenceGenerator(allocationSize = 50) in Tenant.java
    START WITH 1;

CREATE TABLE tenants (
    id          BIGINT       PRIMARY KEY DEFAULT nextval('tenants_seq'),
    name        VARCHAR(128) NOT NULL,
    status      VARCHAR(16)  NOT NULL DEFAULT 'ACTIVE',
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),

    -- Values must match the TenantStatus enum exactly.
    CONSTRAINT chk_tenant_status CHECK (status IN ('ACTIVE', 'SUSPENDED'))
);
