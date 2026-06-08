-- =============================================================
-- V11: Platform users for signup / login (multi-tenant identity)
-- =============================================================

CREATE TABLE app_user (
    id            UUID            PRIMARY KEY DEFAULT gen_random_uuid(),
    email         VARCHAR(255)    NOT NULL,
    password_hash VARCHAR(255)    NOT NULL,
    display_name  VARCHAR(200)    NOT NULL,
    created_at    TIMESTAMPTZ     NOT NULL DEFAULT NOW(),
    updated_at    TIMESTAMPTZ     NOT NULL DEFAULT NOW(),
    CONSTRAINT app_user_email_unique UNIQUE (email)
);

CREATE INDEX idx_app_user_email ON app_user (email);
