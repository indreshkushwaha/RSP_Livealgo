-- V15: Update SENSEX lot size from 10 to 20 in run_config defaults.
--
-- SEBI/BSE revised the SENSEX options contract lot size from 10 to 20.
-- This migration updates any run_config row for PhasedSpread where
-- quantity_per_lot is still the old value (10), meaning it was seeded
-- by the system default and not yet customised by the user.
-- User-modified configs (quantity_per_lot <> 10) are left untouched.

UPDATE run_config
SET    quantity_per_lot = 20,
       updated_at       = NOW()
WHERE  strategy_name    = 'PhasedSpread'
AND    quantity_per_lot  = 10;

COMMENT ON COLUMN run_config.quantity_per_lot IS
    'Number of units per lot. SENSEX standard lot size is 20 as of 2026.';
