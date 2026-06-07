-- =============================================================
-- V1__create_extensions.sql
-- =============================================================
-- Purpose: Enable PostgreSQL extensions needed by this platform.
--
-- Why this is migration V1:
--   Extensions must exist before any table uses their functions
--   (e.g. gen_random_uuid()). This must run first.
--
-- Why gen_random_uuid() instead of application-level UUID?
--   The DB generating IDs means we can insert rows from any tool
--   (psql, migration scripts, admin queries) and always get valid
--   IDs. Application-generated IDs require the app to be running.
-- =============================================================

-- uuid-ossp provides gen_random_uuid() used as DEFAULT on PK columns.
-- IF NOT EXISTS: safe to run even if already installed (idempotent extension creation).
CREATE EXTENSION IF NOT EXISTS "uuid-ossp";

-- pg_stat_statements: tracks per-query execution statistics.
-- Required by postgresql.conf's shared_preload_libraries setting.
-- Enables queries like: SELECT * FROM pg_stat_statements ORDER BY total_exec_time DESC;
CREATE EXTENSION IF NOT EXISTS "pg_stat_statements";

-- =============================================================
-- Database-level timezone enforcement.
-- All timestamps stored as TIMESTAMPTZ are normalised to UTC.
-- Application and tools connecting to this DB will see UTC.
-- This prevents IST/UTC confusion in trading timestamps.
-- =============================================================
ALTER DATABASE trading_db SET timezone TO 'UTC';
