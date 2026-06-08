-- V12: Add strategy_state column to run table.
--
-- Why: The PhasedSpreadStrategy (and any future stateful strategy) needs to persist
--      its own state (e.g. callPairPhase, putPairPhase, pending re-entry legs) in the
--      database so it survives application restarts. A single TEXT column containing a
--      JSON blob is the simplest approach — each strategy owns its own schema inside
--      this column. Existing rows and stateless strategies (ShortStraddle) leave it NULL.
--
-- Design note: TEXT (not JSONB) is intentional — the application deserialises via Jackson,
--              keeping the column opaque to the DB layer. JSONB would require the schema to
--              be known at the DB level, which would couple DB migrations to strategy logic.

ALTER TABLE run
    ADD COLUMN strategy_state TEXT;

COMMENT ON COLUMN run.strategy_state IS
    'Strategy-specific JSON state blob. Owned by the strategy implementation. '
    'May be NULL for stateless strategies (e.g. ShortStraddle).';
