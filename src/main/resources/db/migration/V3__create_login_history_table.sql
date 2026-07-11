-- ============================================================
-- V3: Create Login History table
-- Tracks all authentication events for audit & security
-- ============================================================

CREATE TABLE IF NOT EXISTS login_history
(
    id              UUID         NOT NULL DEFAULT gen_random_uuid(),
    identity_id     UUID         NOT NULL,
    event_type      VARCHAR(30)  NOT NULL, -- LOGIN_SUCCESS, LOGIN_FAILED, LOGOUT, TOKEN_REFRESH
    auth_method     VARCHAR(30)  NOT NULL, -- PHONE_OTP, GOOGLE, GITHUB, APPLE, EMAIL_PASSWORD, PASSKEY
    ip_address      VARCHAR(45),
    user_agent      VARCHAR(512),
    device_id       VARCHAR(128),
    failure_reason  VARCHAR(100),
    metadata        JSONB,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    CONSTRAINT pk_login_history PRIMARY KEY (id),
    CONSTRAINT fk_login_history_identity FOREIGN KEY (identity_id) REFERENCES identities (id) ON DELETE CASCADE
);

CREATE INDEX idx_login_history_identity ON login_history (identity_id);
CREATE INDEX idx_login_history_event ON login_history (event_type);
CREATE INDEX idx_login_history_method ON login_history (auth_method);
CREATE INDEX idx_login_history_created ON login_history (created_at);
CREATE INDEX idx_login_history_identity_event ON login_history (identity_id, event_type, created_at DESC);