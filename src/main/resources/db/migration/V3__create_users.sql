CREATE TABLE users (
    id                   UUID         NOT NULL DEFAULT uuid_generate_v4(),
    full_name            VARCHAR(100),
    email                VARCHAR(150) NOT NULL,
    password_hash        VARCHAR(255) NOT NULL,
    role                 VARCHAR(10)  NOT NULL DEFAULT 'user'
                             CHECK (role IN ('user', 'admin')),
    avatar_url           TEXT,
    is_active            BOOLEAN      NOT NULL DEFAULT TRUE,
    must_change_password BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at           TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at           TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    PRIMARY KEY (id),
    UNIQUE (email)
);

CREATE TRIGGER set_updated_at_users
    BEFORE UPDATE ON users
    FOR EACH ROW EXECUTE FUNCTION trigger_set_updated_at();

COMMENT ON TABLE  users                       IS 'All system accounts — lecturers and admins';
COMMENT ON COLUMN users.must_change_password  IS 'TRUE = first login, force onboarding flow';
COMMENT ON COLUMN users.role                  IS 'user = lecturer/staff, admin = manager';
