-- ============================================================
-- V1: Create Identity table
-- Stores core user identity information
-- ============================================================

CREATE TABLE IF NOT EXISTS identities
(
    id              UUID         NOT NULL DEFAULT gen_random_uuid(),
    phone_number    VARCHAR(20)  NOT NULL,
    phone_verified  BOOLEAN      NOT NULL DEFAULT FALSE,
    status          VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE', -- ACTIVE, BLOCKED, SUSPENDED, DELETED
    last_login_at   TIMESTAMPTZ,
    last_login_ip   VARCHAR(45),
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    version         BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT pk_identities PRIMARY KEY (id),
    CONSTRAINT uq_identities_phone UNIQUE (phone_number)
);

CREATE INDEX idx_identities_phone ON identities (phone_number);
CREATE INDEX idx_identities_status ON identities (status);
CREATE INDEX idx_identities_created_at ON identities (created_at);