-- ============================================================
-- V4: Create OAuth Account table (for future OAuth providers)
-- ============================================================

CREATE TABLE IF NOT EXISTS oauth_accounts
(
    id              UUID         NOT NULL DEFAULT gen_random_uuid(),
    identity_id     UUID         NOT NULL,
    provider        VARCHAR(30)  NOT NULL, -- GOOGLE, GITHUB, APPLE
    provider_user_id VARCHAR(256) NOT NULL,
    email           VARCHAR(256),
    access_token    TEXT,
    refresh_token   TEXT,
    token_expires_at TIMESTAMPTZ,
    metadata        JSONB,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    CONSTRAINT pk_oauth_accounts PRIMARY KEY (id),
    CONSTRAINT fk_oauth_identity FOREIGN KEY (identity_id) REFERENCES identities (id) ON DELETE CASCADE,
    CONSTRAINT uq_oauth_provider_user UNIQUE (provider, provider_user_id)
);

CREATE INDEX idx_oauth_identity ON oauth_accounts (identity_id);
CREATE INDEX idx_oauth_provider ON oauth_accounts (provider);