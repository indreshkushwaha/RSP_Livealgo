-- V14: Associate each run with the run_config that was active when it was created.
--
-- Why: A run's parameters (lot size, stoploss, etc.) are fixed at creation time.
--      Storing the config ID links the run back to its origin configuration for
--      audit purposes. If the user later changes their defaults, existing runs
--      are NOT affected — they keep their own copied parameters.
--
-- Nullable: runs created before V14 (or via direct API without a config) have NULL here.
-- No ON DELETE CASCADE: run_config rows should not be deletable if runs reference them;
--   we use ON DELETE SET NULL for safety so deleting a config doesn't break run history.

ALTER TABLE run
    ADD COLUMN run_config_id UUID
    REFERENCES run_config (id) ON DELETE SET NULL;

CREATE INDEX idx_run_run_config_id ON run (run_config_id);

COMMENT ON COLUMN run.run_config_id IS
    'The run_config that supplied the default values for this run. '
    'NULL for runs created before V14 or created without a saved config.';
