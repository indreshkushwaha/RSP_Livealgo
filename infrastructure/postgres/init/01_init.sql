-- =============================================================
-- PostgreSQL init script
-- Runs ONCE when the container is first created.
-- Creates the application database and user if they don't exist.
-- Flyway handles all schema migrations (see db/migration/).
-- =============================================================

-- Ensure the database exists (created by POSTGRES_DB env var already, but guard here)
-- Grant all privileges to application user
GRANT ALL PRIVILEGES ON DATABASE trading_db TO trading_user;

-- Create a separate schema for better organisation (optional, using public for now)
-- If you later want schema separation (multi-tenant), update application.yml default_schema
