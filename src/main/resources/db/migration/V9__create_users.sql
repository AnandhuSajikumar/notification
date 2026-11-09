-- users: people who log in to the management side on behalf of a tenant.
-- Separate from tenants (the account that owns the data). One user per tenant
-- for now - enforced in the application, not here, so adding teammates later
-- needs no schema change.
-- ("user" is a reserved word in Postgres, hence the plural table name.)

CREATE SEQUENCE users_seq
    INCREMENT BY 50   -- must match @SequenceGenerator(allocationSize = 50) in User.java
    START WITH 1;

CREATE TABLE users (
    id             BIGINT        PRIMARY KEY DEFAULT nextval('users_seq'),
    tenant_id      BIGINT        NOT NULL REFERENCES tenants(id),
    email          VARCHAR(255)  NOT NULL,
    password_hash  VARCHAR(100)  NOT NULL,   -- bcrypt/Argon2 output; salt is embedded in it
    created_at     TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ   NOT NULL DEFAULT now()
);

-- Login is by email alone, so it must be unique across ALL tenants, and
-- case-insensitive so "A@x.com" and "a@x.com" can't both exist.
CREATE UNIQUE INDEX uq_users_email ON users (lower(email));

CREATE INDEX idx_users_tenant ON users (tenant_id);
