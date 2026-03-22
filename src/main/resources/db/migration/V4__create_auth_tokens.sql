-- Refresh tokens — JWT rotation strategy
CREATE TABLE refresh_tokens (
    id         UUID         NOT NULL DEFAULT uuid_generate_v4(),
    user_id    UUID         NOT NULL,
    token      VARCHAR(512) NOT NULL,
    expired_at TIMESTAMPTZ  NOT NULL,
    revoked_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    PRIMARY KEY (id),
    UNIQUE (token),
    CONSTRAINT fk_refresh_user
        FOREIGN KEY (user_id) REFERENCES users(id)
        ON DELETE CASCADE ON UPDATE CASCADE
);

CREATE INDEX idx_refresh_token
    ON refresh_tokens (token)
    WHERE revoked_at IS NULL;

-- Password reset tokens — 15 minute expiry
CREATE TABLE password_reset_tokens (
    id         UUID         NOT NULL DEFAULT uuid_generate_v4(),
    user_id    UUID         NOT NULL,
    token      VARCHAR(255) NOT NULL,
    expired_at TIMESTAMPTZ  NOT NULL,
    used_at    TIMESTAMPTZ,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    PRIMARY KEY (id),
    UNIQUE (token),
    CONSTRAINT fk_reset_user
        FOREIGN KEY (user_id) REFERENCES users(id)
        ON DELETE CASCADE ON UPDATE CASCADE
);

CREATE INDEX idx_reset_token
    ON password_reset_tokens (token)
    WHERE used_at IS NULL;

COMMENT ON COLUMN refresh_tokens.revoked_at       IS 'NULL = still valid';
COMMENT ON COLUMN password_reset_tokens.used_at   IS 'NULL = not yet used, reject if submitted again';
