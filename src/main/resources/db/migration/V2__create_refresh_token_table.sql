-- ============================================================
-- V2: Create Refresh Token table
-- Stores hashed refresh tokens with rotation support
-- ============================================================

CREATE TABLE IF NOT EXISTS refresh_tokens
(
    id             UUID         NOT NULL DEFAULT gen_random_uuid(),
    identity_id    UUID         NOT NULL,
    token_hash     VARCHAR(128) NOT NULL,
    family_id      UUID         NOT NULL,
    device_info    VARCHAR(255),
    ip_address     VARCHAR(45),
    expires_at     TIMESTAMPTZ  NOT NULL,
    revoked        BOOLEAN      NOT NULL DEFAULT FALSE,
    revoked_reason VARCHAR(50),
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    CONSTRAINT pk_refresh_tokens PRIMARY KEY (id),
    CONSTRAINT fk_refresh_tokens_identity FOREIGN KEY (identity_id) REFERENCES identities (id) ON DELETE CASCADE
);

CREATE INDEX idx_refresh_tokens_identity ON refresh_tokens (identity_id);
CREATE INDEX idx_refresh_tokens_hash ON refresh_tokens (token_hash);
CREATE INDEX idx_refresh_tokens_family ON refresh_tokens (family_id);
CREATE INDEX idx_refresh_tokens_expires ON refresh_tokens (expires_at);
CREATE INDEX idx_refresh_tokens_revoked ON refresh_tokens (revoked);