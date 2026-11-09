-- templates: the stable identity (readable key, channel, type) producers refer to.
-- template_versions: the wording, versioned. One version per template is live.

CREATE SEQUENCE templates_seq
    INCREMENT BY 50   -- must match @SequenceGenerator(allocationSize = 50) in Template.java
    START WITH 1;

CREATE TABLE templates (
    id             BIGINT       PRIMARY KEY DEFAULT nextval('templates_seq'),
    tenant_id      BIGINT       NOT NULL REFERENCES tenants(id),
    template_key   VARCHAR(64)  NOT NULL,   -- readable key producers send, e.g. login-otp; immutable
    channel        VARCHAR(16)  NOT NULL,   -- immutable
    template_type  VARCHAR(32)  NOT NULL,   -- identifier from the platform's catalogue in code; immutable
    name           VARCHAR(128) NOT NULL,
    status         VARCHAR(16)  NOT NULL DEFAULT 'ACTIVE',
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),

    -- Includes ARCHIVED templates on purpose: an archived key stays reserved.
    CONSTRAINT uq_template_tenant_key UNIQUE (tenant_id, template_key),
    CONSTRAINT chk_template_channel CHECK (channel IN ('EMAIL', 'SMS', 'PUSH')),
    CONSTRAINT chk_template_status  CHECK (status IN ('ACTIVE', 'ARCHIVED')),
    -- Simple allowed key format: lowercase letters, digits, hyphens.
    CONSTRAINT chk_template_key_format CHECK (template_key ~ '^[a-z0-9]+(-[a-z0-9]+)*$')
);

CREATE INDEX idx_templates_tenant ON templates (tenant_id);

CREATE SEQUENCE template_versions_seq
    INCREMENT BY 50   -- must match @SequenceGenerator(allocationSize = 50) in TemplateVersion.java
    START WITH 1;

CREATE TABLE template_versions (
    id                    BIGINT       PRIMARY KEY DEFAULT nextval('template_versions_seq'),
    template_id           BIGINT       NOT NULL REFERENCES templates(id),
    tenant_id             BIGINT       NOT NULL REFERENCES tenants(id),  -- repeated so row-level security applies directly
    version_number        INT          NOT NULL,
    status                VARCHAR(16)  NOT NULL DEFAULT 'DRAFT',
    is_live               BOOLEAN      NOT NULL DEFAULT FALSE,
    content               JSONB        NOT NULL,   -- shaped per channel; checked at publish time, not here
    required_placeholders JSONB,                   -- captured at publish time
    created_at            TIMESTAMPTZ  NOT NULL DEFAULT now(),
    published_at          TIMESTAMPTZ,
    updated_at            TIMESTAMPTZ  NOT NULL DEFAULT now(),

    CONSTRAINT uq_template_version_number UNIQUE (template_id, version_number),
    CONSTRAINT chk_template_version_status CHECK (status IN ('DRAFT', 'PUBLISHED', 'ARCHIVED')),
    -- A live version must be PUBLISHED: drafts can't go live, and the live
    -- version can't be archived.
    CONSTRAINT chk_live_implies_published CHECK (NOT is_live OR status = 'PUBLISHED')
);

-- At most one live version per template, enforced by the database.
CREATE UNIQUE INDEX uq_template_one_live_version
    ON template_versions (template_id)
    WHERE is_live = TRUE;

CREATE INDEX idx_template_versions_tenant ON template_versions (tenant_id);
